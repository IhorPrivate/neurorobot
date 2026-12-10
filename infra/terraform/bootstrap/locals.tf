data "aws_caller_identity" "current" {}

data "aws_partition" "current" {}

locals {
  account_id = data.aws_caller_identity.current.account_id
  partition  = data.aws_partition.current.partition
  has_domain = var.domain_name != ""

  state_bucket_name = "${var.app}-tfstate-${local.account_id}"
  dump_bucket_name  = "${var.app}-dumps-${local.account_id}"
  state_objects_arn = "arn:${local.partition}:s3:::${local.state_bucket_name}/*"
  dump_bucket_arn   = "arn:${local.partition}:s3:::${local.dump_bucket_name}"
  dump_objects_arn  = "arn:${local.partition}:s3:::${local.dump_bucket_name}/*"

  # ARNs of our own IAM objects are built from names: no cycles, and env uses the same strings.
  workload_boundary_arn  = "arn:${local.partition}:iam::${local.account_id}:policy/${var.app}-workload-boundary"
  manager_boundary_arn   = "arn:${local.partition}:iam::${local.account_id}:policy/${var.app}-manager-boundary"
  manager_policy_arn     = "arn:${local.partition}:iam::${local.account_id}:policy/${var.app}-manager"
  github_deploy_role_arn = "arn:${local.partition}:iam::${local.account_id}:role/${var.app}-github-deploy"
  db_engineer_role_arn   = "arn:${local.partition}:iam::${local.account_id}:role/${var.app}-db-engineer"
  manager_role_arn       = "arn:${local.partition}:iam::${local.account_id}:role/${var.app}-manager"
  db_engineers_group_arn = "arn:${local.partition}:iam::${local.account_id}:group/${var.app}/${var.app}-db-engineers"
  managers_group_arn     = "arn:${local.partition}:iam::${local.account_id}:group/${var.app}/${var.app}-managers"
  viewers_group_arn      = "arn:${local.partition}:iam::${local.account_id}:group/${var.app}/${var.app}-viewers"
  managed_users_arn      = "arn:${local.partition}:iam::${local.account_id}:user/${var.app}/users/*"

  readonly_actions = [
    "autoscaling:Describe*",
    "cloudwatch:Describe*",
    "cloudwatch:Get*",
    "cloudwatch:List*",
    "ec2:Describe*",
    "ecr:Describe*",
    "ecr:List*",
    "ecs:Describe*",
    "ecs:List*",
    "elasticloadbalancing:Describe*",
    "iam:Get*",
    "iam:List*",
    "logs:Describe*",
    "logs:GetLogEvents",
    "logs:FilterLogEvents",
    "rds:Describe*",
    "rds:ListTagsForResource",
    "route53:Get*",
    "route53:List*",
    "acm:Describe*",
    "acm:List*",
    "s3:ListAllMyBuckets",
    "s3:GetBucket*",
    "s3:ListBucket",
    "ssm:DescribeInstanceInformation",
    "sts:GetCallerIdentity",
  ]
}
