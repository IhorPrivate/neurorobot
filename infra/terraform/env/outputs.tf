output "aws_region" {
  description = "Region of the environment."
  value       = var.aws_region
}

output "ecs_cluster_name" {
  description = "ECS cluster name; its ttl tag is read by infra-down."
  value       = aws_ecs_cluster.this.name
}

output "backend_service_name" {
  description = "ECS service of the backend."
  value       = aws_ecs_service.backend.name
}

output "frontend_service_name" {
  description = "ECS service of the frontend."
  value       = aws_ecs_service.frontend.name
}

output "backend_task_family" {
  description = "Task definition family of the backend."
  value       = aws_ecs_task_definition.backend.family
}

output "frontend_task_family" {
  description = "Task definition family of the frontend."
  value       = aws_ecs_task_definition.frontend.family
}

output "backend_container_name" {
  description = "Container name inside the backend task definition."
  value       = "backend"
}

output "frontend_container_name" {
  description = "Container name inside the frontend task definition."
  value       = "frontend"
}

output "ecr_backend_url" {
  description = "ECR repository URL of the backend image."
  value       = aws_ecr_repository.backend.repository_url
}

output "ecr_frontend_url" {
  description = "ECR repository URL of the frontend image."
  value       = aws_ecr_repository.frontend.repository_url
}

output "alb_dns_name" {
  description = "DNS name of the load balancer."
  value       = aws_lb.this.dns_name
}

output "app_url" {
  description = "Public URL of the application (https with a domain, http on the ALB name without)."
  value       = local.app_url
}

output "bastion_instance_id" {
  description = "Instance id of the bastion, the SSM target for sessions and dumps."
  value       = aws_instance.bastion.id
}

output "db_address" {
  description = "Host name of the RDS instance."
  value       = aws_db_instance.this.address
}

output "db_port" {
  description = "Port of the RDS instance."
  value       = aws_db_instance.this.port
}

output "db_name" {
  description = "Database name."
  value       = var.db_name
}

output "db_username" {
  description = "Master user name of the database."
  value       = var.db_username
}

output "db_secret_arn" {
  description = "ARN of the Secrets Manager secret that holds the generated master password."
  value       = aws_db_instance.this.master_user_secret[0].secret_arn
}

output "app_secret_arn" {
  description = "ARN of the Secrets Manager secret with the generated admin password and recovery pepper."
  value       = aws_secretsmanager_secret.app.arn
}

output "files_bucket" {
  description = "Name of the files bucket."
  value       = aws_s3_bucket.files.bucket
}

output "dump_bucket" {
  description = "Name of the persistent bootstrap bucket that receives database dumps under dumps/."
  value       = local.dump_bucket
}

output "ttl" {
  description = "Expiry of this environment as RFC 3339 UTC, or none."
  value       = var.ttl
}
