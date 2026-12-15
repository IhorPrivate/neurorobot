# Boundary of every role the pipeline creates: caps workloads, so the pipeline cannot mint an admin role.
resource "aws_iam_policy" "workload_boundary" {
  name        = "${var.app}-workload-boundary"
  description = "Permissions boundary of ECS instance, task and bastion roles."
  policy      = local.workload_policy
}

# The manager policy is both the manager's rights and the boundary of every user it creates (same document).
resource "aws_iam_policy" "manager" {
  name        = "${var.app}-manager"
  description = "Rights of the manager role."
  policy      = local.manager_policy
}

resource "aws_iam_policy" "manager_boundary" {
  name        = "${var.app}-manager-boundary"
  description = "Permissions boundary of the manager role and of the users it creates."
  policy      = local.manager_policy
}

locals {
  workload_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Sid    = "Workloads"
        Effect = "Allow"
        Action = [
          "ecs:*",
          "ecr:GetAuthorizationToken",
          "ecr:BatchCheckLayerAvailability",
          "ecr:GetDownloadUrlForLayer",
          "ecr:BatchGetImage",
          "logs:CreateLogStream",
          "logs:PutLogEvents",
          "logs:DescribeLogStreams",
          "ssm:UpdateInstanceInformation",
          "ssm:ListAssociations",
          "ssm:ListInstanceAssociations",
          "ssm:DescribeAssociation",
          "ssm:GetDocument",
          "ssm:DescribeDocument",
          "ssm:GetManifest",
          "ssm:GetParameter",
          "ssm:GetParameters",
          "ssm:PutInventory",
          "ssm:PutComplianceItems",
          "ssm:PutConfigurePackageResult",
          "ssm:UpdateAssociationStatus",
          "ssm:UpdateInstanceAssociationStatus",
          "ssm:GetDeployablePatchSnapshotForInstance",
          "ssmmessages:*",
          "ec2messages:*",
          "ec2:DescribeInstances",
          "ec2:DescribeTags",
          "cloudwatch:PutMetricData",
          "secretsmanager:GetSecretValue",
          "s3:GetObject",
          "s3:PutObject",
          "s3:DeleteObject",
          "s3:ListBucket",
          "kms:Decrypt",
        ]
        Resource = "*"
      },
    ]
  })

  manager_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Sid      = "ReadOnly"
        Effect   = "Allow"
        Action   = local.readonly_actions
        Resource = "*"
      },
      {
        Sid    = "ManageUsersInPath"
        Effect = "Allow"
        Action = [
          "iam:DeleteUser",
          "iam:TagUser",
          "iam:UntagUser",
          "iam:CreateLoginProfile",
          "iam:UpdateLoginProfile",
          "iam:DeleteLoginProfile",
          "iam:CreateAccessKey",
          "iam:UpdateAccessKey",
          "iam:DeleteAccessKey",
          "iam:DeactivateMFADevice",
          "iam:ResyncMFADevice",
        ]
        Resource = local.managed_users_arn
      },
      {
        Sid    = "CreateUsersWithBoundary"
        Effect = "Allow"
        Action = [
          "iam:CreateUser",
          "iam:PutUserPermissionsBoundary",
          "iam:AttachUserPolicy",
          "iam:DetachUserPolicy",
        ]
        Resource = local.managed_users_arn
        Condition = {
          StringEquals = {
            "iam:PermissionsBoundary" = local.manager_boundary_arn
          }
        }
      },
      {
        Sid      = "AttachOnlyAllowedPolicies"
        Effect   = "Deny"
        Action   = "iam:AttachUserPolicy"
        Resource = "*"
        Condition = {
          ArnNotEquals = {
            "iam:PolicyARN" = var.manager_attachable_policies
          }
        }
      },
      {
        Sid      = "AddUsersToViewers"
        Effect   = "Allow"
        Action   = ["iam:AddUserToGroup", "iam:RemoveUserFromGroup"]
        Resource = local.viewers_group_arn
      },
      {
        Sid    = "DenyBoundaryRemoval"
        Effect = "Deny"
        Action = [
          "iam:DeleteUserPermissionsBoundary",
          "iam:DeleteRolePermissionsBoundary",
        ]
        Resource = "*"
      },
      {
        Sid    = "DenyBoundaryPolicyChange"
        Effect = "Deny"
        Action = [
          "iam:CreatePolicyVersion",
          "iam:DeletePolicy",
          "iam:DeletePolicyVersion",
          "iam:SetDefaultPolicyVersion",
        ]
        Resource = [
          local.manager_boundary_arn,
          local.workload_boundary_arn,
          local.manager_policy_arn,
        ]
      },
      {
        Sid       = "DenyProtectedPrincipals"
        Effect    = "Deny"
        NotAction = ["iam:Get*", "iam:List*"]
        Resource = [
          local.github_deploy_role_arn,
          local.db_engineer_role_arn,
          local.manager_role_arn,
          local.db_engineers_group_arn,
          local.managers_group_arn,
        ]
      },
      {
        Sid      = "DenyInlineUserPolicies"
        Effect   = "Deny"
        Action   = "iam:PutUserPolicy"
        Resource = "*"
      },
      {
        Sid    = "DenySecretsAndState"
        Effect = "Deny"
        Action = ["secretsmanager:GetSecretValue", "s3:GetObject"]
        Resource = [
          "arn:${local.partition}:secretsmanager:*:${local.account_id}:secret:*",
          local.state_objects_arn,
          local.dump_objects_arn,
        ]
      },
    ]
  })
}
