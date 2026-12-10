# one place for names and the single DNS switch, so every file builds names the same way
locals {
  name                  = "${var.app}-${var.env_name}"
  has_domain            = var.domain_name != ""
  account_id            = data.aws_caller_identity.current.account_id
  partition             = data.aws_partition.current.partition
  azs                   = slice(sort(data.aws_availability_zones.available.names), 0, 2)
  workload_boundary_arn = "arn:${local.partition}:iam::${local.account_id}:policy/${var.app}-workload-boundary"
  dump_bucket           = "${var.app}-dumps-${local.account_id}"
  app_url               = local.has_domain ? "https://${var.domain_name}" : "http://${aws_lb.this.dns_name}"
  app_listener_arn      = local.has_domain ? aws_lb_listener.https[0].arn : aws_lb_listener.http.arn
}

# account facts and AMI ids are read, not typed, so the stack is portable between accounts and regions
data "aws_caller_identity" "current" {}

data "aws_partition" "current" {}

data "aws_availability_zones" "available" {
  state = "available"
}

data "aws_ssm_parameter" "ecs_ami" {
  name = "/aws/service/ecs/optimized-ami/amazon-linux-2023/recommended/image_id"
}

data "aws_ssm_parameter" "bastion_ami" {
  name = "/aws/service/ami-amazon-linux-latest/al2023-ami-kernel-default-arm64"
}
