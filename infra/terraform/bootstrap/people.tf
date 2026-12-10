# Two roles for people, both assumed with MFA from the groups below; the manager is held by its boundary.
resource "aws_iam_role" "manager" {
  name                 = "${var.app}-manager"
  description          = "Creates and manages IAM users under /${var.app}/users/ within the manager boundary."
  assume_role_policy   = local.people_trust
  permissions_boundary = local.manager_boundary_arn

  depends_on = [aws_iam_policy.manager_boundary]
}

resource "aws_iam_role" "db_engineer" {
  name               = "${var.app}-db-engineer"
  description        = "Reaches the database through the bastion and operates the RDS instance."
  assume_role_policy = local.people_trust
}

resource "aws_iam_policy" "db_engineer" {
  name        = "${var.app}-db-engineer"
  description = "Rights of the db-engineer role."
  policy      = local.db_engineer_policy
}

resource "aws_iam_role_policy_attachment" "manager" {
  role       = aws_iam_role.manager.name
  policy_arn = aws_iam_policy.manager.arn
}

resource "aws_iam_role_policy_attachment" "db_engineer" {
  role       = aws_iam_role.db_engineer.name
  policy_arn = aws_iam_policy.db_engineer.arn
}

# Groups: membership is the only thing a human needs to reach a role; viewers get the manager's read list.
resource "aws_iam_group" "db_engineers" {
  name = "${var.app}-db-engineers"
  path = "/${var.app}/"
}

resource "aws_iam_group" "managers" {
  name = "${var.app}-managers"
  path = "/${var.app}/"
}

resource "aws_iam_group" "viewers" {
  name = "${var.app}-viewers"
  path = "/${var.app}/"
}

resource "aws_iam_group_policy" "db_engineers_assume" {
  name   = "assume-db-engineer"
  group  = aws_iam_group.db_engineers.name
  policy = local.db_engineers_assume_policy
}

resource "aws_iam_group_policy" "managers_assume" {
  name   = "assume-manager"
  group  = aws_iam_group.managers.name
  policy = local.managers_assume_policy
}

# The manager can add any IAM user to viewers, so the group grants only the manager's own read list (no object, secret or parameter reads).
resource "aws_iam_group_policy" "viewers_read" {
  name   = "viewers-read"
  group  = aws_iam_group.viewers.name
  policy = local.viewers_policy
}

locals {
  people_trust = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Sid    = "AccountWithMfa"
        Effect = "Allow"
        Principal = {
          AWS = "arn:${local.partition}:iam::${local.account_id}:root"
        }
        Action = "sts:AssumeRole"
        Condition = {
          Bool = {
            "aws:MultiFactorAuthPresent" = "true"
          }
        }
      },
    ]
  })

  db_engineer_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Sid      = "RdsRead"
        Effect   = "Allow"
        Action   = ["rds:Describe*", "rds:ListTagsForResource"]
        Resource = "*"
      },
      {
        Sid    = "RdsOperate"
        Effect = "Allow"
        Action = [
          "rds:ModifyDBInstance",
          "rds:RebootDBInstance",
          "rds:CreateDBSnapshot",
          "rds:StartDBInstance",
          "rds:StopDBInstance",
        ]
        Resource = "*"
        Condition = {
          StringEquals = {
            "aws:ResourceTag/app" = var.app
          }
        }
      },
      {
        Sid      = "BastionSession"
        Effect   = "Allow"
        Action   = "ssm:StartSession"
        Resource = "arn:${local.partition}:ec2:*:${local.account_id}:instance/*"
        Condition = {
          StringEquals = {
            "ssm:resourceTag/role" = "bastion"
          }
        }
      },
      {
        Sid      = "PortForwardDocument"
        Effect   = "Allow"
        Action   = "ssm:StartSession"
        Resource = "arn:${local.partition}:ssm:*::document/AWS-StartPortForwardingSessionToRemoteHost"
      },
      {
        Sid      = "OwnSessions"
        Effect   = "Allow"
        Action   = ["ssm:TerminateSession", "ssm:ResumeSession"]
        Resource = "arn:${local.partition}:ssm:*:${local.account_id}:session/*"
      },
      {
        Sid    = "Discover"
        Effect = "Allow"
        Action = [
          "ec2:DescribeInstances",
          "ssm:DescribeInstanceInformation",
          "ssm:DescribeSessions",
          "ssm:GetConnectionStatus",
        ]
        Resource = "*"
      },
      {
        Sid    = "DbSecretRead"
        Effect = "Allow"
        Action = [
          "secretsmanager:GetSecretValue",
          "secretsmanager:DescribeSecret",
        ]
        Resource = "arn:${local.partition}:secretsmanager:*:${local.account_id}:secret:rds!db-*"
      },
      {
        Sid    = "Dumps"
        Effect = "Allow"
        Action = [
          "s3:GetObject",
          "s3:PutObject",
          "s3:ListBucket",
        ]
        Resource = [local.dump_bucket_arn, local.dump_objects_arn]
      },
    ]
  })

  viewers_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Sid      = "ReadOnly"
        Effect   = "Allow"
        Action   = local.readonly_actions
        Resource = "*"
      },
    ]
  })

  db_engineers_assume_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Sid      = "AssumeRole"
        Effect   = "Allow"
        Action   = "sts:AssumeRole"
        Resource = local.db_engineer_role_arn
      },
    ]
  })

  managers_assume_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Sid      = "AssumeRole"
        Effect   = "Allow"
        Action   = "sts:AssumeRole"
        Resource = local.manager_role_arn
      },
    ]
  })
}
