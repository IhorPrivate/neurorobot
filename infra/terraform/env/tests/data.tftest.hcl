# Rows E05-E07: private database, cheapest PostgreSQL 18 without a password in state, SSM-only bastion.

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
  target          = aws_security_group.alb
  override_during = plan

  values = {
    id = "sg-alb"
  }
}

override_resource {
  target          = aws_security_group.ecs
  override_during = plan

  values = {
    id = "sg-ecs"
  }
}

override_resource {
  target          = aws_security_group.rds
  override_during = plan

  values = {
    id = "sg-rds"
  }
}

override_resource {
  target          = aws_security_group.bastion
  override_during = plan

  values = {
    id = "sg-bastion"
  }
}

run "e05_rds_private" {
  command = plan

  assert {
    condition     = aws_db_instance.this.publicly_accessible == false
    error_message = "E05: RDS must not be publicly accessible"
  }

  assert {
    condition     = aws_db_subnet_group.this.subnet_ids == toset(aws_subnet.private[*].id)
    error_message = "E05: the DB subnet group must hold the private subnets"
  }

  assert {
    condition     = length([for r in concat([aws_vpc_security_group_ingress_rule.alb_http, aws_vpc_security_group_ingress_rule.ecs_from_alb, aws_vpc_security_group_ingress_rule.rds_from_ecs, aws_vpc_security_group_ingress_rule.rds_from_bastion], aws_vpc_security_group_ingress_rule.alb_https, aws_vpc_security_group_ingress_rule.bastion_nat_from_vpc) : r if r.security_group_id == aws_security_group.rds.id]) == 2 && toset([for r in [for r in concat([aws_vpc_security_group_ingress_rule.alb_http, aws_vpc_security_group_ingress_rule.ecs_from_alb, aws_vpc_security_group_ingress_rule.rds_from_ecs, aws_vpc_security_group_ingress_rule.rds_from_bastion], aws_vpc_security_group_ingress_rule.alb_https, aws_vpc_security_group_ingress_rule.bastion_nat_from_vpc) : r if r.security_group_id == aws_security_group.rds.id] : r.referenced_security_group_id]) == toset([aws_security_group.ecs.id, aws_security_group.bastion.id])
    error_message = "E05: RDS ingress only from the ECS and bastion SGs"
  }

  assert {
    condition     = alltrue([for r in [for r in concat([aws_vpc_security_group_ingress_rule.alb_http, aws_vpc_security_group_ingress_rule.ecs_from_alb, aws_vpc_security_group_ingress_rule.rds_from_ecs, aws_vpc_security_group_ingress_rule.rds_from_bastion], aws_vpc_security_group_ingress_rule.alb_https, aws_vpc_security_group_ingress_rule.bastion_nat_from_vpc) : r if r.security_group_id == aws_security_group.rds.id] : r.from_port == 5432 && r.to_port == 5432 && r.cidr_ipv4 == null && r.cidr_ipv6 == null])
    error_message = "E05: RDS ingress on 5432 from SGs, never from a CIDR"
  }
}

run "e06_rds_cheapest" {
  command = plan

  assert {
    condition     = aws_db_instance.this.instance_class == "db.t4g.micro" && aws_db_instance.this.multi_az == false
    error_message = "E06: db.t4g.micro and single AZ"
  }

  assert {
    condition     = aws_db_instance.this.allocated_storage == 20 && aws_db_instance.this.storage_type == "gp3"
    error_message = "E06: 20 GB gp3"
  }

  assert {
    condition     = aws_db_instance.this.engine == "postgres" && aws_db_instance.this.engine_version == "18"
    error_message = "E06: PostgreSQL 18"
  }

  assert {
    condition     = aws_db_instance.this.manage_master_user_password == true && aws_db_instance.this.password == null
    error_message = "E06: the master password is managed by RDS and never in state"
  }

  assert {
    condition     = aws_db_instance.this.backup_retention_period == 1
    error_message = "E06: backup retention 1 day"
  }
}

run "e07_bastion_ssm_only" {
  command = plan

  assert {
    condition     = aws_instance.bastion.key_name == null || aws_instance.bastion.key_name == ""
    error_message = "E07: the bastion must have no key pair"
  }

  assert {
    condition     = aws_instance.bastion.subnet_id == aws_subnet.public[0].id
    error_message = "E07: the bastion sits in public[0]"
  }

  assert {
    condition     = aws_instance.bastion.tags["role"] == "bastion"
    error_message = "E07: the bastion carries role = bastion"
  }

  assert {
    condition     = one(aws_instance.bastion.metadata_options).http_tokens == "required"
    error_message = "E07: the bastion requires IMDSv2"
  }

  assert {
    condition     = alltrue([for r in [for r in concat([aws_vpc_security_group_ingress_rule.alb_http, aws_vpc_security_group_ingress_rule.ecs_from_alb, aws_vpc_security_group_ingress_rule.rds_from_ecs, aws_vpc_security_group_ingress_rule.rds_from_bastion], aws_vpc_security_group_ingress_rule.alb_https, aws_vpc_security_group_ingress_rule.bastion_nat_from_vpc) : r if r.security_group_id == aws_security_group.bastion.id] : r.from_port != 22 && r.cidr_ipv4 != "0.0.0.0/0"])
    error_message = "E07: no bastion ingress on 22 or from 0.0.0.0/0"
  }

  assert {
    condition     = aws_iam_role_policy_attachment.bastion_ssm.policy_arn == "arn:aws:iam::aws:policy/AmazonSSMManagedInstanceCore" && aws_iam_role_policy_attachment.bastion_ssm.role == aws_iam_role.bastion.name
    error_message = "E07: the bastion role must carry AmazonSSMManagedInstanceCore"
  }
}
