output "aws_region" {
  description = "Region of the stacks."
  value       = var.aws_region
}

output "state_bucket" {
  description = "Bucket holding the Terraform state (TF_STATE_BUCKET)."
  value       = aws_s3_bucket.state.bucket
}

output "dump_bucket" {
  description = "Bucket receiving database dumps."
  value       = aws_s3_bucket.dumps.bucket
}

output "github_deploy_role_arn" {
  description = "Role assumed by GitHub Actions (AWS_DEPLOY_ROLE_ARN)."
  value       = aws_iam_role.github_deploy.arn
}

output "db_engineer_role_arn" {
  description = "Role of database engineers."
  value       = aws_iam_role.db_engineer.arn
}

output "manager_role_arn" {
  description = "Role of managers of IAM users."
  value       = aws_iam_role.manager.arn
}

output "manager_boundary_arn" {
  description = "Permissions boundary every user created by the manager must carry."
  value       = aws_iam_policy.manager_boundary.arn
}

output "workload_boundary_arn" {
  description = "Permissions boundary of the roles created by the deploy role."
  value       = aws_iam_policy.workload_boundary.arn
}

output "hosted_zone_id" {
  description = "Route53 zone id; empty without a domain."
  value       = try(aws_route53_zone.this[0].zone_id, "")
}

output "name_servers" {
  description = "Name servers to set at the registrar; empty without a domain."
  value       = try(aws_route53_zone.this[0].name_servers, [])
}
