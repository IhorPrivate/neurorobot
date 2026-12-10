# GitHub Actions signs in with OIDC instead of stored keys; the trust is pinned to one repository and environment.
resource "aws_iam_openid_connect_provider" "github" {
  url            = "https://token.actions.githubusercontent.com"
  client_id_list = ["sts.amazonaws.com"]
}

resource "aws_iam_role" "github_deploy" {
  name               = "${var.app}-github-deploy"
  description        = "Assumed by the GitHub environment that applies and destroys the env stack."
  assume_role_policy = local.github_deploy_trust
}

# Deploy rights: what env creates, plus IAM roles only under /<app>/ and only with the workload boundary.
resource "aws_iam_policy" "github_deploy" {
  name        = "${var.app}-github-deploy"
  description = "Rights of the deploy role."
  policy      = local.github_deploy_policy
}

resource "aws_iam_role_policy_attachment" "github_deploy" {
  role       = aws_iam_role.github_deploy.name
  policy_arn = aws_iam_policy.github_deploy.arn
}

locals {
  github_deploy_trust = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Sid    = "GithubOidc"
        Effect = "Allow"
        Principal = {
          Federated = aws_iam_openid_connect_provider.github.arn
        }
        Action = "sts:AssumeRoleWithWebIdentity"
        Condition = {
          StringEquals = {
            "token.actions.githubusercontent.com:aud" = "sts.amazonaws.com"
            "token.actions.githubusercontent.com:sub" = "repo:${var.github_repository}:environment:${var.github_environment}"
          }
        }
      },
    ]
  })

  github_deploy_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Sid    = "EnvServices"
        Effect = "Allow"
        Action = [
          "ec2:*",
          "elasticloadbalancing:*",
          "ecs:*",
          "ecr:*",
          "rds:*",
          "autoscaling:*",
          "logs:*",
          "acm:*",
          "cloudwatch:*",
          "route53:*",
          "ssm:GetParameter*",
          "ssm:SendCommand",
          "ssm:GetCommandInvocation",
          "ssm:DescribeInstanceInformation",
          "sts:GetCallerIdentity",
          "kms:DescribeKey",
          "tag:GetResources",
        ]
        Resource = "*"
      },
      {
        Sid      = "RdsManagedSecret"
        Effect   = "Allow"
        Action   = "secretsmanager:*"
        Resource = "arn:${local.partition}:secretsmanager:*:${local.account_id}:secret:rds!*"
      },
      {
        Sid    = "AppSecret"
        Effect = "Allow"
        Action = [
          "secretsmanager:CreateSecret",
          "secretsmanager:DescribeSecret",
          "secretsmanager:GetSecretValue",
          "secretsmanager:PutSecretValue",
          "secretsmanager:UpdateSecret",
          "secretsmanager:DeleteSecret",
          "secretsmanager:TagResource",
          "secretsmanager:UntagResource",
          "secretsmanager:GetResourcePolicy",
          "secretsmanager:ListSecretVersionIds",
        ]
        Resource = "arn:${local.partition}:secretsmanager:*:${local.account_id}:secret:${var.app}-*"
      },
      {
        Sid    = "AppBuckets"
        Effect = "Allow"
        Action = "s3:*"
        Resource = [
          "arn:${local.partition}:s3:::${var.app}-*",
          "arn:${local.partition}:s3:::${var.app}-*/*",
        ]
      },
      {
        Sid    = "WorkloadRolesWithBoundary"
        Effect = "Allow"
        Action = [
          "iam:CreateRole",
          "iam:PutRolePermissionsBoundary",
          "iam:AttachRolePolicy",
          "iam:DetachRolePolicy",
          "iam:PutRolePolicy",
          "iam:DeleteRolePolicy",
        ]
        Resource = "arn:${local.partition}:iam::${local.account_id}:role/${var.app}/*"
        Condition = {
          StringEquals = {
            "iam:PermissionsBoundary" = local.workload_boundary_arn
          }
        }
      },
      {
        Sid    = "WorkloadRolesManage"
        Effect = "Allow"
        Action = [
          "iam:GetRole",
          "iam:DeleteRole",
          "iam:TagRole",
          "iam:UntagRole",
          "iam:UpdateAssumeRolePolicy",
          "iam:ListRolePolicies",
          "iam:ListAttachedRolePolicies",
          "iam:GetRolePolicy",
          "iam:ListInstanceProfilesForRole",
          "iam:PassRole",
          "iam:CreateInstanceProfile",
          "iam:DeleteInstanceProfile",
          "iam:GetInstanceProfile",
          "iam:AddRoleToInstanceProfile",
          "iam:RemoveRoleFromInstanceProfile",
          "iam:TagInstanceProfile",
          "iam:UntagInstanceProfile",
          "iam:GetPolicy",
          "iam:GetPolicyVersion",
        ]
        Resource = [
          "arn:${local.partition}:iam::${local.account_id}:role/${var.app}/*",
          "arn:${local.partition}:iam::${local.account_id}:instance-profile/${var.app}/*",
          "arn:${local.partition}:iam::${local.account_id}:policy/*",
        ]
      },
      {
        Sid      = "ServiceLinkedRoles"
        Effect   = "Allow"
        Action   = "iam:CreateServiceLinkedRole"
        Resource = "arn:${local.partition}:iam::${local.account_id}:role/aws-service-role/*"
        Condition = {
          StringEquals = {
            "iam:AWSServiceName" = [
              "ecs.amazonaws.com",
              "autoscaling.amazonaws.com",
              "elasticloadbalancing.amazonaws.com",
              "rds.amazonaws.com",
            ]
          }
        }
      },
      {
        Sid    = "DenyBoundaryRemoval"
        Effect = "Deny"
        Action = [
          "iam:DeleteRolePermissionsBoundary",
          "iam:DeleteUserPermissionsBoundary",
        ]
        Resource = "*"
      },
    ]
  })
}
