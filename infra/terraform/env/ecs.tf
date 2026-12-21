# the cluster carries the ttl tag explicitly because infra-down reads it from here; insights are off to save cost
resource "aws_ecs_cluster" "this" {
  name = local.name

  setting {
    name  = "containerInsights"
    value = "disabled"
  }

  tags = {
    ttl = var.ttl
  }
}

# container instances in private subnets, IMDSv2 only, no public IP
resource "aws_launch_template" "ecs" {
  name_prefix            = "${local.name}-ecs-"
  image_id               = data.aws_ssm_parameter.ecs_ami.insecure_value
  instance_type          = var.ecs_instance_type
  update_default_version = true

  user_data = base64encode(templatefile("${path.module}/templates/ecs-user-data.sh.tftpl", {
    cluster_name = aws_ecs_cluster.this.name
  }))

  iam_instance_profile {
    name = aws_iam_instance_profile.ecs_instance.name
  }

  metadata_options {
    http_tokens                 = "required"
    http_put_response_hop_limit = 1
  }

  network_interfaces {
    associate_public_ip_address = false
    security_groups             = [aws_security_group.ecs.id]
  }
}

# the ASG force-deletes and has no scale-in protection, so destroy never waits on running instances
resource "aws_autoscaling_group" "ecs" {
  name                  = "${local.name}-ecs"
  min_size              = var.asg_min_size
  max_size              = var.asg_max_size
  desired_capacity      = var.asg_min_size
  vpc_zone_identifier   = aws_subnet.private[*].id
  force_delete          = true
  protect_from_scale_in = false

  launch_template {
    id      = aws_launch_template.ecs.id
    version = aws_launch_template.ecs.latest_version
  }

  tag {
    key                 = "AmazonECSManaged"
    value               = "true"
    propagate_at_launch = true
  }

  tag {
    key                 = "Name"
    value               = "${local.name}-ecs"
    propagate_at_launch = true
  }

  tag {
    key                 = "app"
    value               = var.app
    propagate_at_launch = true
  }

  tag {
    key                 = "env"
    value               = var.env_name
    propagate_at_launch = true
  }

  tag {
    key                 = "ttl"
    value               = var.ttl
    propagate_at_launch = true
  }

  # the capacity provider owns the desired capacity after creation
  lifecycle {
    ignore_changes = [desired_capacity]
  }

  # instances boot only when the ECS agent can reach its endpoint, and destroy keeps that path until they are gone:
  # the services are destroyed before the ASG (through the capacity provider), so the agent still reports their tasks
  # stopped; without these the services hang in DRAINING with the agent disconnected
  depends_on = [
    aws_route.private_nat_instance,
    aws_route.private_nat_gateway,
    aws_route_table_association.private,
    aws_route_table_association.public,
    aws_vpc_security_group_egress_rule.ecs_all_out,
    aws_vpc_security_group_ingress_rule.bastion_nat_from_vpc,
    aws_vpc_security_group_egress_rule.bastion_all_out,
    aws_iam_role_policy_attachment.ecs_instance_ecs,
  ]
}

# managed termination protection stays DISABLED, otherwise destroy hangs on instances that still run tasks
resource "aws_ecs_capacity_provider" "asg" {
  name = "${local.name}-asg"

  auto_scaling_group_provider {
    auto_scaling_group_arn         = aws_autoscaling_group.ecs.arn
    managed_termination_protection = "DISABLED"

    managed_scaling {
      status          = "ENABLED"
      target_capacity = 100
    }
  }
}

resource "aws_ecs_cluster_capacity_providers" "this" {
  cluster_name       = aws_ecs_cluster.this.name
  capacity_providers = [aws_ecs_capacity_provider.asg.name]

  default_capacity_provider_strategy {
    capacity_provider = aws_ecs_capacity_provider.asg.name
    weight            = 1
  }
}

# bridge mode with dynamic host ports lets two tasks share one instance; secrets come from Secrets Manager, never from environment
resource "aws_ecs_task_definition" "backend" {
  family                   = "${local.name}-backend"
  network_mode             = "bridge"
  requires_compatibilities = ["EC2"]
  execution_role_arn       = aws_iam_role.task_execution.arn
  task_role_arn            = aws_iam_role.backend_task.arn

  container_definitions = jsonencode([
    {
      name      = "backend"
      image     = "${aws_ecr_repository.backend.repository_url}:${var.image_tag}"
      memory    = var.backend_memory
      essential = true

      portMappings = [{ containerPort = 8080, hostPort = 0, protocol = "tcp" }]

      environment = [
        for key, value in merge(
          {
            NEUROROBOT_AUTH_ADMIN_USERNAME = var.admin_username
            NEUROROBOT_COOKIE_SECURE       = tostring(local.has_domain)
            NEUROROBOT_FILES_BUCKET        = aws_s3_bucket.files.bucket
            NEUROROBOT_PUBLIC_BASE_URL     = local.app_url
            SPRING_DATASOURCE_URL          = "jdbc:postgresql://${aws_db_instance.this.address}:5432/${var.db_name}"
            SPRING_DATASOURCE_USERNAME     = var.db_username
            SPRING_PROFILES_ACTIVE         = "aws"
          },
          var.backend_extra_environment
        ) : { name = key, value = value }
      ]

      secrets = [
        { name = "NEUROROBOT_AUTH_ADMIN_PASSWORD", valueFrom = "${aws_secretsmanager_secret.app.arn}:adminPassword::" },
        { name = "NEUROROBOT_AUTH_RECOVERYPEPPER", valueFrom = "${aws_secretsmanager_secret.app.arn}:recoveryPepper::" },
        { name = "SPRING_DATASOURCE_PASSWORD", valueFrom = "${aws_db_instance.this.master_user_secret[0].secret_arn}:password::" },
      ]

      healthCheck = {
        command     = ["CMD-SHELL", "bash -c 'exec 3<>/dev/tcp/127.0.0.1/8080 && printf \"GET /actuator/health HTTP/1.0\\r\\n\\r\\n\" >&3 && grep -q UP <&3'"]
        interval    = 15
        timeout     = 5
        retries     = 4
        startPeriod = 60
      }

      logConfiguration = {
        logDriver = "awslogs"

        options = {
          "awslogs-group"         = aws_cloudwatch_log_group.backend.name
          "awslogs-region"        = var.aws_region
          "awslogs-stream-prefix" = "ecs"
        }
      }
    }
  ])

  # the secret value and the execution role's read policy must exist before a task can start
  depends_on = [aws_secretsmanager_secret_version.app, aws_iam_role_policy.task_execution]
}

resource "aws_ecs_task_definition" "frontend" {
  family                   = "${local.name}-frontend"
  network_mode             = "bridge"
  requires_compatibilities = ["EC2"]
  execution_role_arn       = aws_iam_role.task_execution.arn

  container_definitions = jsonencode([
    {
      name      = "frontend"
      image     = "${aws_ecr_repository.frontend.repository_url}:${var.image_tag}"
      memory    = var.frontend_memory
      essential = true

      portMappings = [{ containerPort = 8080, hostPort = 0, protocol = "tcp" }]

      environment = [
        { name = "BACKEND_ORIGIN", value = local.app_url },
        { name = "NGINX_RESOLVER", value = "169.254.169.253" },
      ]

      healthCheck = {
        command     = ["CMD-SHELL", "wget -q --spider http://127.0.0.1:8080/healthz || exit 1"]
        interval    = 15
        timeout     = 5
        retries     = 3
        startPeriod = 10
      }

      logConfiguration = {
        logDriver = "awslogs"

        options = {
          "awslogs-group"         = aws_cloudwatch_log_group.frontend.name
          "awslogs-region"        = var.aws_region
          "awslogs-stream-prefix" = "ecs"
        }
      }
    }
  ])
}

# one backend task only (it is the STOMP broker); depends_on and ignore_changes keep destroy ordered and CD deploys from fighting Terraform
resource "aws_ecs_service" "backend" {
  name                               = "${local.name}-backend"
  cluster                            = aws_ecs_cluster.this.id
  task_definition                    = aws_ecs_task_definition.backend.arn
  desired_count                      = 1
  deployment_minimum_healthy_percent = 100
  deployment_maximum_percent         = 200
  health_check_grace_period_seconds  = 90

  capacity_provider_strategy {
    capacity_provider = aws_ecs_capacity_provider.asg.name
    weight            = 1
  }

  deployment_circuit_breaker {
    enable   = true
    rollback = true
  }

  load_balancer {
    target_group_arn = aws_lb_target_group.backend.arn
    container_name   = "backend"
    container_port   = 8080
  }

  ordered_placement_strategy {
    type  = "binpack"
    field = "memory"
  }

  lifecycle {
    ignore_changes = [task_definition, desired_count]
  }

  depends_on = [aws_ecs_cluster_capacity_providers.this, aws_lb_listener_rule.backend, aws_lb_listener.http]
}

resource "aws_ecs_service" "frontend" {
  name                               = "${local.name}-frontend"
  cluster                            = aws_ecs_cluster.this.id
  task_definition                    = aws_ecs_task_definition.frontend.arn
  desired_count                      = 1
  deployment_minimum_healthy_percent = 100
  deployment_maximum_percent         = 200
  health_check_grace_period_seconds  = 90

  capacity_provider_strategy {
    capacity_provider = aws_ecs_capacity_provider.asg.name
    weight            = 1
  }

  deployment_circuit_breaker {
    enable   = true
    rollback = true
  }

  load_balancer {
    target_group_arn = aws_lb_target_group.frontend.arn
    container_name   = "frontend"
    container_port   = 8080
  }

  ordered_placement_strategy {
    type  = "binpack"
    field = "memory"
  }

  lifecycle {
    ignore_changes = [task_definition, desired_count]
  }

  depends_on = [aws_ecs_cluster_capacity_providers.this, aws_lb_listener_rule.backend, aws_lb_listener.http]
}
