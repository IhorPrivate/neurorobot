# Rows E15-E19: shutdown as a job, role boundaries, ttl, least privilege, output contract.

mock_provider "aws" {
  override_during = plan
  source          = "./tests/mocks"
}

variables {
  domain_name = ""
}

override_resource {
  target          = aws_secretsmanager_secret.app
  override_during = plan

  values = {
    arn = "arn:aws:secretsmanager:eu-central-1:123456789012:secret:neurorobot-demo/app-AbCdEf"
  }
}

override_resource {
  target          = aws_s3_bucket.files
  override_during = plan

  values = {
    arn = "arn:aws:s3:::neurorobot-demo-files-123456789012"
  }
}

run "e15_destroy_without_steps_a" {
  command = plan

  assert {
    condition     = aws_db_instance.this.deletion_protection == false && aws_db_instance.this.skip_final_snapshot == true
    error_message = "E15: RDS must be destroyable without a snapshot"
  }

  assert {
    condition     = aws_s3_bucket.files.force_destroy == true && aws_ecr_repository.backend.force_delete == true && aws_ecr_repository.frontend.force_delete == true
    error_message = "E15: bucket and ECR repositories must be force-deleted by default"
  }

  assert {
    condition     = aws_lb.this.enable_deletion_protection == false
    error_message = "E15: the ALB must have no deletion protection"
  }
}

run "e15_destroy_without_steps_b" {
  command = plan

  variables {
    force_destroy = false
  }

  assert {
    condition     = aws_s3_bucket.files.force_destroy == false && aws_ecr_repository.backend.force_delete == false && aws_ecr_repository.frontend.force_delete == false
    error_message = "E15: force_destroy = false must reach the bucket and both ECR repositories"
  }
}

run "e16_role_boundaries" {
  command = plan

  assert {
    condition     = alltrue([for r in [aws_iam_role.ecs_instance, aws_iam_role.task_execution, aws_iam_role.backend_task, aws_iam_role.bastion] : r.path == "/neurorobot/"])
    error_message = "E16: every env role sits under /neurorobot/"
  }

  assert {
    condition     = alltrue([for r in [aws_iam_role.ecs_instance, aws_iam_role.task_execution, aws_iam_role.backend_task, aws_iam_role.bastion] : r.permissions_boundary == "arn:aws:iam::123456789012:policy/neurorobot-workload-boundary"])
    error_message = "E16: every env role carries the workload boundary"
  }
}

run "e17_ttl" {
  command = plan

  variables {
    ttl = "2026-12-12T18:00:00Z"
  }

  assert {
    condition     = aws_ecs_cluster.this.tags["ttl"] == "2026-12-12T18:00:00Z"
    error_message = "E17: the cluster must carry the ttl tag"
  }

  assert {
    condition     = alltrue([for k in ["ttl", "app", "env"] : one([for t in aws_autoscaling_group.ecs.tag : t if t.key == k]).propagate_at_launch == true])
    error_message = "E17: ASG tags ttl, app and env must be propagated"
  }

  assert {
    condition     = one([for t in aws_autoscaling_group.ecs.tag : t if t.key == "ttl"]).value == "2026-12-12T18:00:00Z"
    error_message = "E17: the ASG ttl tag must carry the ttl"
  }

  assert {
    condition     = output.ttl == "2026-12-12T18:00:00Z"
    error_message = "E17: output ttl must equal the variable"
  }
}

run "e18_least_privilege" {
  command = plan

  assert {
    condition     = toset(flatten([one([for s in jsondecode(aws_iam_role_policy.task_execution.policy).Statement : s if s.Sid == "ReadDbSecret"]).Resource])) == toset([aws_db_instance.this.master_user_secret[0].secret_arn, aws_secretsmanager_secret.app.arn])
    error_message = "E18: the execution role reads only the database and app secrets"
  }

  assert {
    condition     = toset(flatten([one([for s in jsondecode(aws_iam_role_policy.backend_task.policy).Statement : s if s.Sid == "FilesBucket"]).Resource])) == toset([aws_s3_bucket.files.arn, "${aws_s3_bucket.files.arn}/*"])
    error_message = "E18: FilesBucket only on the files bucket"
  }

  assert {
    condition     = toset(flatten([one([for s in jsondecode(aws_iam_role_policy.bastion.policy).Statement : s if s.Sid == "DumpAndSecret"]).Resource])) == toset(["arn:aws:s3:::neurorobot-dumps-123456789012/dumps/*", aws_db_instance.this.master_user_secret[0].secret_arn])
    error_message = "E18: bastion DumpAndSecret only on dumps/* and the database secret"
  }
}

run "e19_outputs" {
  command = plan

  assert {
    condition     = output.ecs_cluster_name == "neurorobot-demo"
    error_message = "E19: cluster name"
  }

  assert {
    condition     = output.backend_service_name == "neurorobot-demo-backend" && output.frontend_service_name == "neurorobot-demo-frontend"
    error_message = "E19: service names"
  }

  assert {
    condition     = output.backend_task_family == "neurorobot-demo-backend" && output.frontend_task_family == "neurorobot-demo-frontend"
    error_message = "E19: task families"
  }

  assert {
    condition     = output.backend_container_name == "backend" && output.frontend_container_name == "frontend"
    error_message = "E19: container names"
  }

  assert {
    condition     = output.dump_bucket == "neurorobot-dumps-123456789012" && output.files_bucket == "neurorobot-demo-files-123456789012"
    error_message = "E19: bucket names"
  }

  assert {
    condition     = alltrue([for v in [output.aws_region, output.ecs_cluster_name, output.backend_service_name, output.frontend_service_name, output.backend_task_family, output.frontend_task_family, output.backend_container_name, output.frontend_container_name, output.ecr_backend_url, output.ecr_frontend_url, output.alb_dns_name, output.app_url, output.bastion_instance_id, output.db_address, output.db_port, output.db_name, output.db_username, output.db_secret_arn, output.files_bucket, output.dump_bucket, output.ttl] : v != null])
    error_message = "E19: all 21 outputs of the feature 18 contract must be set"
  }
}
