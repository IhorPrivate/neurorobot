# Rows B04-B18: deploy role trust and limits, boundaries, manager and db-engineer policies, group to role mapping.

mock_provider "aws" {
  override_during = plan
  source          = "./tests/mocks"
}

variables {
  domain_name = ""
}

run "b04_oidc_trust" {
  command = plan

  assert {
    condition     = one([for s in jsondecode(aws_iam_role.github_deploy.assume_role_policy).Statement : s if s.Sid == "GithubOidc"]).Condition.StringEquals["token.actions.githubusercontent.com:sub"] == "repo:IhorPrivate@68461858/neurorobot@1490779176:environment:aws"
    error_message = "B04: deploy role trust must be pinned to repo:IhorPrivate@68461858/neurorobot@1490779176:environment:aws"
  }

  assert {
    condition     = one([for s in jsondecode(aws_iam_role.github_deploy.assume_role_policy).Statement : s if s.Sid == "GithubOidc"]).Condition.StringEquals["token.actions.githubusercontent.com:aud"] == "sts.amazonaws.com"
    error_message = "B04: deploy role trust audience must be sts.amazonaws.com"
  }

  assert {
    condition     = !contains(keys(one([for s in jsondecode(aws_iam_role.github_deploy.assume_role_policy).Statement : s if s.Sid == "GithubOidc"]).Condition), "StringLike")
    error_message = "B04: deploy role trust must not use a StringLike wildcard"
  }
}

run "b05_workload_roles_boundary" {
  command = plan

  assert {
    condition     = toset(flatten([one([for s in jsondecode(aws_iam_policy.github_deploy.policy).Statement : s if s.Sid == "WorkloadRolesWithBoundary"]).Resource])) == toset(["arn:aws:iam::123456789012:role/neurorobot/*"])
    error_message = "B05: WorkloadRolesWithBoundary must apply to role/neurorobot/* only"
  }

  assert {
    condition     = one([for s in jsondecode(aws_iam_policy.github_deploy.policy).Statement : s if s.Sid == "WorkloadRolesWithBoundary"]).Condition.StringEquals["iam:PermissionsBoundary"] == "arn:aws:iam::123456789012:policy/neurorobot-workload-boundary"
    error_message = "B05: role creation must require the workload boundary"
  }
}

run "b06_deploy_limits" {
  command = plan

  assert {
    condition     = alltrue([for s in jsondecode(aws_iam_policy.github_deploy.policy).Statement : s.Effect != "Allow" || length([for a in flatten([try(s.Action, [])]) : a if contains(["*", "iam:*"], a)]) == 0])
    error_message = "B06: no Allow of the deploy policy may grant * or iam:*"
  }

  assert {
    condition     = one([for s in jsondecode(aws_iam_policy.github_deploy.policy).Statement : s if s.Sid == "DenyBoundaryRemoval"]).Effect == "Deny"
    error_message = "B06: DenyBoundaryRemoval must be a Deny"
  }
}

run "b07_workload_boundary" {
  command = plan

  assert {
    condition     = length([for s in jsondecode(aws_iam_policy.workload_boundary.policy).Statement : s if length([for a in flatten([try(s.Action, [])]) : a if a == "*" || startswith(a, "iam:") || startswith(a, "sts:")]) > 0]) == 0
    error_message = "B07: workload boundary must contain no *, iam: or sts: action"
  }
}

run "b08_manager_boundary_condition" {
  command = plan

  assert {
    condition     = alltrue([for s in jsondecode(aws_iam_policy.manager.policy).Statement : s.Effect != "Allow" || length([for a in flatten([try(s.Action, [])]) : a if contains(["iam:CreateUser", "iam:PutUserPermissionsBoundary", "iam:AttachUserPolicy", "iam:DetachUserPolicy"], a)]) == 0 || try(s.Condition.StringEquals["iam:PermissionsBoundary"], "") == "arn:aws:iam::123456789012:policy/neurorobot-manager-boundary"])
    error_message = "B08: every Allow of user create or policy attach must require the manager boundary"
  }

  assert {
    condition     = alltrue([for sid in ["ManageUsersInPath", "CreateUsersWithBoundary"] : toset(flatten([one([for s in jsondecode(aws_iam_policy.manager.policy).Statement : s if s.Sid == sid]).Resource])) == toset(["arn:aws:iam::123456789012:user/neurorobot/users/*"])])
    error_message = "B08: user statements must apply to user/neurorobot/users/* only"
  }

  assert {
    condition     = alltrue([for s in jsondecode(aws_iam_policy.manager.policy).Statement : s.Effect != "Allow" || length([for a in flatten([try(s.Action, [])]) : a if contains(["iam:AddUserToGroup", "iam:RemoveUserFromGroup"], a)]) == 0 || toset(flatten([s.Resource])) == toset(["arn:aws:iam::123456789012:group/neurorobot/neurorobot-viewers"])])
    error_message = "B08: group membership must apply to the viewers group only"
  }
}

run "b09_attachable_policies" {
  command = plan

  variables {
    manager_attachable_policies = ["arn:aws:iam::aws:policy/ReadOnlyAccess", "arn:aws:iam::123456789012:policy/custom-x"]
  }

  assert {
    condition     = one([for s in jsondecode(aws_iam_policy.manager.policy).Statement : s if s.Sid == "AttachOnlyAllowedPolicies"]).Effect == "Deny"
    error_message = "B09: AttachOnlyAllowedPolicies must be a Deny"
  }

  assert {
    condition     = toset(one([for s in jsondecode(aws_iam_policy.manager.policy).Statement : s if s.Sid == "AttachOnlyAllowedPolicies"]).Condition.ArnNotEquals["iam:PolicyARN"]) == toset(var.manager_attachable_policies)
    error_message = "B09: the Deny must be conditioned on var.manager_attachable_policies"
  }
}

run "b10_deny_statements" {
  command = plan

  assert {
    condition     = one([for s in jsondecode(aws_iam_policy.manager.policy).Statement : s if s.Sid == "DenyBoundaryRemoval"]).Effect == "Deny" && contains(flatten([one([for s in jsondecode(aws_iam_policy.manager.policy).Statement : s if s.Sid == "DenyBoundaryRemoval"]).Action]), "iam:DeleteUserPermissionsBoundary")
    error_message = "B10: boundary removal must be denied"
  }

  assert {
    condition     = one([for s in jsondecode(aws_iam_policy.manager.policy).Statement : s if s.Sid == "DenyBoundaryPolicyChange"]).Effect == "Deny" && alltrue([for a in ["arn:aws:iam::123456789012:policy/neurorobot-manager-boundary", "arn:aws:iam::123456789012:policy/neurorobot-workload-boundary"] : contains(flatten([one([for s in jsondecode(aws_iam_policy.manager.policy).Statement : s if s.Sid == "DenyBoundaryPolicyChange"]).Resource]), a)])
    error_message = "B10: DenyBoundaryPolicyChange must cover both boundary ARNs"
  }

  assert {
    condition     = one([for s in jsondecode(aws_iam_policy.manager.policy).Statement : s if s.Sid == "DenyProtectedPrincipals"]).Effect == "Deny" && alltrue([for a in ["arn:aws:iam::123456789012:role/neurorobot-github-deploy", "arn:aws:iam::123456789012:role/neurorobot-db-engineer", "arn:aws:iam::123456789012:role/neurorobot-manager", "arn:aws:iam::123456789012:group/neurorobot/neurorobot-db-engineers", "arn:aws:iam::123456789012:group/neurorobot/neurorobot-managers"] : contains(flatten([one([for s in jsondecode(aws_iam_policy.manager.policy).Statement : s if s.Sid == "DenyProtectedPrincipals"]).Resource]), a)])
    error_message = "B10: DenyProtectedPrincipals must cover 3 role and 2 group ARNs"
  }

  assert {
    condition     = one([for s in jsondecode(aws_iam_policy.manager.policy).Statement : s if s.Sid == "DenyInlineUserPolicies"]).Effect == "Deny"
    error_message = "B10: inline user policies must be denied"
  }

  assert {
    condition     = one([for s in jsondecode(aws_iam_policy.manager.policy).Statement : s if s.Sid == "DenySecretsAndState"]).Effect == "Deny" && contains(flatten([one([for s in jsondecode(aws_iam_policy.manager.policy).Statement : s if s.Sid == "DenySecretsAndState"]).Action]), "secretsmanager:GetSecretValue") && contains(flatten([one([for s in jsondecode(aws_iam_policy.manager.policy).Statement : s if s.Sid == "DenySecretsAndState"]).Resource]), "arn:aws:s3:::neurorobot-tfstate-123456789012/*")
    error_message = "B10: DenySecretsAndState must deny GetSecretValue and the state objects"
  }
}

run "b11_manager_no_privilege_paths" {
  command = plan

  assert {
    condition     = alltrue([for s in jsondecode(aws_iam_policy.manager.policy).Statement : s.Effect != "Allow" || length([for a in flatten([try(s.Action, [])]) : a if contains(["iam:CreateRole", "iam:AttachRolePolicy", "iam:PutRolePolicy", "iam:CreatePolicy", "iam:PassRole", "sts:AssumeRole", "iam:*", "*"], a)]) == 0])
    error_message = "B11: no Allow of the manager policy may contain a role, policy or assume-role action"
  }
}

run "b12_manager_boundary_equals_policy" {
  command = plan

  assert {
    condition     = aws_iam_policy.manager_boundary.policy == aws_iam_policy.manager.policy
    error_message = "B12: boundary document must equal the manager policy document"
  }

  assert {
    condition     = aws_iam_policy.manager_boundary.name == "neurorobot-manager-boundary"
    error_message = "B12: boundary policy name"
  }

  assert {
    condition     = aws_iam_role.manager.permissions_boundary == "arn:aws:iam::123456789012:policy/neurorobot-manager-boundary"
    error_message = "B12: manager role must carry the manager boundary"
  }
}

run "b13_people_trust_mfa" {
  command = plan

  assert {
    condition     = alltrue([for t in [one([for s in jsondecode(aws_iam_role.manager.assume_role_policy).Statement : s if s.Sid == "AccountWithMfa"]), one([for s in jsondecode(aws_iam_role.db_engineer.assume_role_policy).Statement : s if s.Sid == "AccountWithMfa"])] : t.Principal.AWS == "arn:aws:iam::123456789012:root" && t.Condition.Bool["aws:MultiFactorAuthPresent"] == "true"])
    error_message = "B13: manager and db-engineer trust the account root and require MFA"
  }
}

run "b14_db_engineer_ssm" {
  command = plan

  assert {
    condition     = one([for s in jsondecode(aws_iam_policy.db_engineer.policy).Statement : s if s.Sid == "BastionSession"]).Condition.StringEquals["ssm:resourceTag/role"] == "bastion"
    error_message = "B14: BastionSession must be conditioned on the bastion tag"
  }

  assert {
    condition     = toset(flatten([one([for s in jsondecode(aws_iam_policy.db_engineer.policy).Statement : s if s.Sid == "PortForwardDocument"]).Resource])) == toset(["arn:aws:ssm:*::document/AWS-StartPortForwardingSessionToRemoteHost"])
    error_message = "B14: PortForwardDocument must name the port-forwarding document"
  }

  assert {
    condition     = alltrue([for s in jsondecode(aws_iam_policy.db_engineer.policy).Statement : !contains(flatten([try(s.Action, [])]), "ssm:SendCommand")])
    error_message = "B14: db-engineer must not have ssm:SendCommand"
  }
}

run "b15_db_engineer_rds" {
  command = plan

  assert {
    condition     = one([for s in jsondecode(aws_iam_policy.db_engineer.policy).Statement : s if s.Sid == "RdsOperate"]).Condition.StringEquals["aws:ResourceTag/app"] == "neurorobot"
    error_message = "B15: RdsOperate must be conditioned on the app tag"
  }

  assert {
    condition     = alltrue([for s in jsondecode(aws_iam_policy.db_engineer.policy).Statement : length([for a in flatten([try(s.Action, [])]) : a if a == "rds:*" || startswith(a, "rds:Delete")]) == 0])
    error_message = "B15: db-engineer must have no rds:* and no rds:Delete*"
  }

  assert {
    condition     = toset(flatten([one([for s in jsondecode(aws_iam_policy.db_engineer.policy).Statement : s if s.Sid == "DbSecretRead"]).Resource])) == toset(["arn:aws:secretsmanager:*:123456789012:secret:rds!db-*"])
    error_message = "B15: DbSecretRead must be limited to secret:rds!db-*"
  }
}

run "b16_group_role_mapping" {
  command = plan

  assert {
    condition     = alltrue([for s in jsondecode(aws_iam_group_policy.db_engineers_assume.policy).Statement : toset(flatten([s.Resource])) == toset(["arn:aws:iam::123456789012:role/neurorobot-db-engineer"])])
    error_message = "B16: db-engineers may assume only the db-engineer role"
  }

  assert {
    condition     = alltrue([for s in jsondecode(aws_iam_group_policy.managers_assume.policy).Statement : toset(flatten([s.Resource])) == toset(["arn:aws:iam::123456789012:role/neurorobot-manager"])])
    error_message = "B16: managers may assume only the manager role"
  }

  assert {
    condition     = aws_iam_group_policy.viewers_read.group == "neurorobot-viewers" && toset(flatten([one([for s in jsondecode(aws_iam_group_policy.viewers_read.policy).Statement : s if s.Sid == "ReadOnly"]).Action])) == toset(flatten([one([for s in jsondecode(aws_iam_policy.manager.policy).Statement : s if s.Sid == "ReadOnly"]).Action]))
    error_message = "B16: viewers must carry exactly the manager's ReadOnly list"
  }
}

run "b17_viewers_no_object_reads" {
  command = plan

  assert {
    condition     = alltrue([for a in flatten([for s in concat(jsondecode(aws_iam_group_policy.viewers_read.policy).Statement, jsondecode(aws_iam_policy.manager.policy).Statement) : flatten([try(s.Action, [])]) if s.Effect == "Allow"]) : alltrue([for d in ["s3:GetObject", "s3:GetObjectVersion", "secretsmanager:GetSecretValue", "ssm:GetParameter", "ssm:GetParameters", "rds:DownloadDBLogFilePortion"] : length(regexall("^${replace(a, "*", ".*")}$", d)) == 0])])
    error_message = "B17: no Allow reachable through viewers or the manager boundary may read objects, secrets, parameters or RDS logs"
  }

  assert {
    condition     = alltrue([for a in ["arn:aws:s3:::neurorobot-tfstate-123456789012/*", "arn:aws:s3:::neurorobot-dumps-123456789012/*"] : contains(flatten([one([for s in jsondecode(aws_iam_policy.manager.policy).Statement : s if s.Sid == "DenySecretsAndState"]).Resource]), a)])
    error_message = "B17: DenySecretsAndState must cover the state and the dump objects"
  }
}

run "b18_deploy_kms_describe" {
  command = plan

  assert {
    condition     = contains(flatten([one([for s in jsondecode(aws_iam_policy.github_deploy.policy).Statement : s if s.Sid == "EnvServices"]).Action]), "kms:DescribeKey")
    error_message = "B18: the deploy role needs kms:DescribeKey for RDS ManageMasterUserPassword"
  }
}

run "b19_deploy_tag_get_resources" {
  command = plan

  assert {
    condition     = contains(flatten([one([for s in jsondecode(aws_iam_policy.github_deploy.policy).Statement : s if s.Sid == "EnvServices"]).Action]), "tag:GetResources")
    error_message = "B19: the deploy role needs tag:GetResources for the leftover check"
  }
}
