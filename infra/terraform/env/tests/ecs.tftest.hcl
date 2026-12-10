# Rows E08-E12, E22 and E23: capacity provider and ASG, services, task definitions, ALB routing, app secret.

mock_provider "aws" {
  override_during = plan
  source          = "./tests/mocks"
}

variables {
  domain_name = ""
}

override_resource {
  target          = aws_subnet.public
  override_during = plan

  values = {
    id = "subnet-public"
  }
}

override_resource {
  target          = aws_subnet.private
  override_during = plan

  values = {
    id = "subnet-private"
  }
}

override_resource {
  target          = aws_lb_target_group.backend
  override_during = plan

  values = {
    arn = "arn:aws:elasticloadbalancing:eu-central-1:123456789012:targetgroup/neurorobot-demo-backend/0123456789abcdef"
  }
}

override_resource {
  target          = aws_lb_target_group.frontend
  override_during = plan

  values = {
    arn = "arn:aws:elasticloadbalancing:eu-central-1:123456789012:targetgroup/neurorobot-demo-frontend/0123456789abcdef"
  }
}

override_resource {
  target          = aws_secretsmanager_secret.app
  override_during = plan

  values = {
    arn = "arn:aws:secretsmanager:eu-central-1:123456789012:secret:neurorobot-demo/app-AbCdEf"
  }
}

run "e08_capacity_provider_strategy" {
  command = plan

  assert {
    condition     = alltrue([for s in [aws_ecs_service.backend, aws_ecs_service.frontend] : one(s.capacity_provider_strategy).capacity_provider == aws_ecs_capacity_provider.asg.name])
    error_message = "E08: both services must use the ASG capacity provider"
  }

  assert {
    condition     = alltrue([for s in [aws_ecs_service.backend, aws_ecs_service.frontend] : s.launch_type == null || s.launch_type == ""])
    error_message = "E08: no service may set launch_type"
  }

  assert {
    condition     = one(aws_ecs_cluster_capacity_providers.this.default_capacity_provider_strategy).capacity_provider == aws_ecs_capacity_provider.asg.name
    error_message = "E08: the cluster default strategy must use the ASG capacity provider"
  }
}

run "e09_asg_and_capacity_provider" {
  command = plan

  assert {
    condition     = one(aws_ecs_capacity_provider.asg.auto_scaling_group_provider).managed_termination_protection == "DISABLED"
    error_message = "E09: managed termination protection must be DISABLED"
  }

  assert {
    condition     = one(one(aws_ecs_capacity_provider.asg.auto_scaling_group_provider).managed_scaling).status == "ENABLED" && one(one(aws_ecs_capacity_provider.asg.auto_scaling_group_provider).managed_scaling).target_capacity == 100
    error_message = "E09: managed scaling ENABLED with target 100"
  }

  assert {
    condition     = aws_autoscaling_group.ecs.vpc_zone_identifier == toset(aws_subnet.private[*].id)
    error_message = "E09: the ASG must run in the private subnets"
  }

  assert {
    condition     = aws_autoscaling_group.ecs.min_size == 1 && aws_autoscaling_group.ecs.max_size == 2
    error_message = "E09: ASG min 1 max 2"
  }

  assert {
    condition     = aws_autoscaling_group.ecs.force_delete == true && aws_autoscaling_group.ecs.protect_from_scale_in == false
    error_message = "E09: the ASG must force-delete and not protect from scale-in"
  }

  assert {
    condition     = one([for t in aws_autoscaling_group.ecs.tag : t if t.key == "AmazonECSManaged"]).propagate_at_launch == true
    error_message = "E09: AmazonECSManaged must be propagated"
  }

  assert {
    condition     = one(aws_launch_template.ecs.metadata_options).http_tokens == "required" && one(aws_launch_template.ecs.metadata_options).http_put_response_hop_limit == 1
    error_message = "E09: launch template IMDSv2 with hop limit 1"
  }

  assert {
    condition     = tostring(one(aws_launch_template.ecs.network_interfaces).associate_public_ip_address) == "false"
    error_message = "E09: container instances get no public IP"
  }

  assert {
    condition     = strcontains(base64decode(aws_launch_template.ecs.user_data), "ECS_CLUSTER=neurorobot-demo")
    error_message = "E09: user data must join the neurorobot-demo cluster"
  }
}

run "e10_backend_service" {
  command = plan

  assert {
    condition     = aws_ecs_service.backend.desired_count == 1
    error_message = "E10: one backend task (the STOMP broker lives in one JVM)"
  }

  assert {
    condition     = one(aws_ecs_service.backend.deployment_circuit_breaker).enable == true && one(aws_ecs_service.backend.deployment_circuit_breaker).rollback == true
    error_message = "E10: circuit breaker with rollback"
  }

  assert {
    condition     = aws_ecs_service.backend.deployment_minimum_healthy_percent == 100 && aws_ecs_service.backend.deployment_maximum_percent == 200 && aws_ecs_service.backend.health_check_grace_period_seconds == 90
    error_message = "E10: 100/200 deployment and grace 90"
  }

  assert {
    condition     = one(aws_ecs_service.backend.load_balancer).container_name == "backend" && one(aws_ecs_service.backend.load_balancer).container_port == 8080 && one(aws_ecs_service.backend.load_balancer).target_group_arn == aws_lb_target_group.backend.arn
    error_message = "E10: backend container 8080 behind the backend target group"
  }
}

run "e11_task_definitions" {
  command = plan

  assert {
    condition     = aws_ecs_task_definition.backend.network_mode == "bridge" && aws_ecs_task_definition.frontend.network_mode == "bridge"
    error_message = "E11: bridge network mode"
  }

  assert {
    condition     = alltrue([for d in [jsondecode(aws_ecs_task_definition.backend.container_definitions)[0], jsondecode(aws_ecs_task_definition.frontend.container_definitions)[0]] : d.portMappings[0].containerPort == 8080 && d.portMappings[0].hostPort == 0])
    error_message = "E11: port 8080 with a dynamic host port"
  }

  assert {
    condition     = strcontains(join(" ", jsondecode(aws_ecs_task_definition.backend.container_definitions)[0].healthCheck.command), "/actuator/health")
    error_message = "E11: backend health check on /actuator/health"
  }

  assert {
    condition     = endswith(one([for e in jsondecode(aws_ecs_task_definition.backend.container_definitions)[0].secrets : e if e.name == "SPRING_DATASOURCE_PASSWORD"]).valueFrom, ":password::")
    error_message = "E11: the datasource password comes from the secret key password"
  }

  assert {
    condition     = endswith(one([for e in jsondecode(aws_ecs_task_definition.backend.container_definitions)[0].environment : e if e.name == "SPRING_DATASOURCE_URL"]).value, ":5432/neurorobot")
    error_message = "E11: datasource URL ends with :5432/neurorobot"
  }

  assert {
    condition     = length([for e in jsondecode(aws_ecs_task_definition.backend.container_definitions)[0].environment : e if strcontains(e.name, "PASSWORD")]) == 0
    error_message = "E11: no environment variable of the backend may carry a password"
  }

  assert {
    condition     = strcontains(join(" ", jsondecode(aws_ecs_task_definition.frontend.container_definitions)[0].healthCheck.command), "/healthz")
    error_message = "E11: frontend health check on /healthz"
  }

  assert {
    condition     = one([for e in jsondecode(aws_ecs_task_definition.frontend.container_definitions)[0].environment : e if e.name == "BACKEND_ORIGIN"]).value == output.app_url
    error_message = "E11: BACKEND_ORIGIN must equal app_url"
  }

  assert {
    condition     = one([for e in jsondecode(aws_ecs_task_definition.backend.container_definitions)[0].environment : e if e.name == "NEUROROBOT_PUBLIC_BASE_URL"]).value == output.app_url
    error_message = "E11: NEUROROBOT_PUBLIC_BASE_URL must equal app_url (WebSocket origin, join and screen URLs)"
  }

  assert {
    condition     = length([for e in jsondecode(aws_ecs_task_definition.frontend.container_definitions)[0].environment : e if e.name == "NGINX_RESOLVER"]) == 1
    error_message = "E11: the frontend must set NGINX_RESOLVER"
  }

  assert {
    condition     = jsondecode(aws_ecs_task_definition.backend.container_definitions)[0].logConfiguration.options["awslogs-group"] == aws_cloudwatch_log_group.backend.name && jsondecode(aws_ecs_task_definition.frontend.container_definitions)[0].logConfiguration.options["awslogs-group"] == aws_cloudwatch_log_group.frontend.name
    error_message = "E11: awslogs groups must be the Terraform log groups"
  }

  assert {
    condition     = aws_cloudwatch_log_group.backend.retention_in_days == 7 && aws_cloudwatch_log_group.frontend.retention_in_days == 7
    error_message = "E11: log retention 7 days"
  }
}

run "e12_alb_routing" {
  command = plan

  assert {
    condition     = aws_lb.this.idle_timeout >= 300
    error_message = "E12: ALB idle timeout must be at least 300 s"
  }

  assert {
    condition     = aws_lb.this.client_keep_alive >= 1800
    error_message = "E12: ALB client keep-alive must cover 30 minutes"
  }

  assert {
    condition     = one(one(aws_lb_listener_rule.backend.condition).path_pattern).values == toset(["/api/*", "/ws", "/ws/*"])
    error_message = "E12: listener rule paths /api/*, /ws, /ws/*"
  }

  assert {
    condition     = one(aws_lb_listener_rule.backend.action).type == "forward" && one(aws_lb_listener_rule.backend.action).target_group_arn == aws_lb_target_group.backend.arn
    error_message = "E12: the rule must forward to the backend target group"
  }

  assert {
    condition     = one(aws_lb_target_group.backend.health_check).path == "/actuator/health"
    error_message = "E12: backend target group health path"
  }

  assert {
    condition     = one(aws_lb_target_group.backend.stickiness).type == "lb_cookie" && one(aws_lb_target_group.backend.stickiness).enabled == true
    error_message = "E12: backend target group lb_cookie stickiness"
  }

  assert {
    condition     = one(aws_lb_target_group.frontend.health_check).path == "/healthz"
    error_message = "E12: frontend target group health path"
  }
}

run "e22_app_secret" {
  command = plan

  assert {
    condition     = alltrue([for n in ["NEUROROBOT_AUTH_ADMIN_PASSWORD", "NEUROROBOT_AUTH_RECOVERYPEPPER"] : startswith(one([for e in jsondecode(aws_ecs_task_definition.backend.container_definitions)[0].secrets : e if e.name == n]).valueFrom, aws_secretsmanager_secret.app.arn)])
    error_message = "E22: admin password and pepper must come from the app secret in secrets"
  }

  assert {
    condition     = length([for e in jsondecode(aws_ecs_task_definition.backend.container_definitions)[0].environment : e if contains(["NEUROROBOT_AUTH_ADMIN_PASSWORD", "NEUROROBOT_AUTH_RECOVERYPEPPER"], e.name)]) == 0
    error_message = "E22: admin password and pepper must never be in environment"
  }

  assert {
    condition     = aws_secretsmanager_secret.app.name == "neurorobot-demo/app" && aws_secretsmanager_secret.app.recovery_window_in_days == 0
    error_message = "E22: the app secret is named neurorobot-demo/app with recovery window 0"
  }

  assert {
    condition     = one([for e in jsondecode(aws_ecs_task_definition.backend.container_definitions)[0].environment : e if e.name == "NEUROROBOT_AUTH_ADMIN_USERNAME"]).value == "teacher"
    error_message = "E22: the admin user name goes to NEUROROBOT_AUTH_ADMIN_USERNAME"
  }
}

run "e23_ecs_credit_specification" {
  command = plan

  assert {
    condition     = alltrue([for c in aws_launch_template.ecs.credit_specification : c.cpu_credits != "standard"])
    error_message = "E23: the ECS launch template must not force standard credits (no launch credits, throttled lessons)"
  }
}
