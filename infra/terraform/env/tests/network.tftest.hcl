# Rows E01-E04, E20, E21: subnets, NAT switch, validation, files bucket and S3 endpoint, security group ingress.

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
  target          = aws_route_table.private
  override_during = plan

  values = {
    id = "rtb-private"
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

run "e01_subnets" {
  command = plan

  assert {
    condition     = length(aws_subnet.public) == 2 && length(aws_subnet.private) == 2
    error_message = "E01: two public and two private subnets"
  }

  assert {
    condition     = length(toset(aws_subnet.public[*].availability_zone)) == 2 && length(toset(aws_subnet.private[*].availability_zone)) == 2
    error_message = "E01: subnets must sit in two distinct AZs"
  }

  assert {
    condition     = [for s in aws_subnet.private : s.cidr_block] == ["10.40.10.0/24", "10.40.11.0/24"]
    error_message = "E01: private CIDRs must be 10.40.10.0/24 and 10.40.11.0/24"
  }

  assert {
    condition     = alltrue([for s in concat(aws_subnet.public, aws_subnet.private) : s.map_public_ip_on_launch == false])
    error_message = "E01: no subnet may map public IPs"
  }

  assert {
    condition     = [for a in aws_route_table_association.private : a.subnet_id] == aws_subnet.private[*].id && alltrue([for a in aws_route_table_association.private : a.route_table_id == aws_route_table.private.id])
    error_message = "E01: private subnets must be associated with the private route table"
  }
}

run "e02_nat_instance" {
  command = plan

  variables {
    nat_mode = "instance"
  }

  assert {
    condition     = length(aws_route.private_nat_instance) == 1 && length(aws_route.private_nat_gateway) == 0
    error_message = "E02: instance mode has the instance route and no gateway route"
  }

  assert {
    condition     = length(aws_eip.nat) == 0 && length(aws_nat_gateway.this) == 0
    error_message = "E02: instance mode has no EIP and no NAT gateway"
  }

  assert {
    condition     = aws_instance.bastion.source_dest_check == false
    error_message = "E02: the NAT bastion must have source_dest_check = false"
  }

  assert {
    condition     = length(aws_vpc_security_group_ingress_rule.bastion_nat_from_vpc) == 1
    error_message = "E02: bastion_nat_from_vpc must exist in instance mode"
  }
}

run "e03_nat_gateway" {
  command = plan

  variables {
    nat_mode = "gateway"
  }

  assert {
    condition     = length(aws_nat_gateway.this) == 1 && length(aws_eip.nat) == 1
    error_message = "E03: gateway mode has one NAT gateway and one EIP"
  }

  assert {
    condition     = length(aws_route.private_nat_gateway) == 1 && length(aws_route.private_nat_instance) == 0
    error_message = "E03: gateway mode has the gateway route and no instance route"
  }

  assert {
    condition     = length(aws_vpc_security_group_ingress_rule.bastion_nat_from_vpc) == 0
    error_message = "E03: bastion_nat_from_vpc must not exist in gateway mode"
  }
}

run "e04_validation_a" {
  command         = plan
  expect_failures = [var.nat_mode]

  variables {
    nat_mode = "foo"
  }
}

run "e04_validation_b" {
  command         = plan
  expect_failures = [var.ttl]

  variables {
    ttl = "tomorrow"
  }
}

run "e04_validation_c" {
  command         = plan
  expect_failures = [var.domain_name]

  variables {
    domain_name = "Bad_Domain"
  }
}

run "e04_validation_d" {
  command = plan

  variables {
    ttl = "none"
  }

  assert {
    condition     = output.ttl == "none"
    error_message = "E04: ttl none must plan"
  }
}

run "e04_validation_e" {
  command = plan

  variables {
    ttl = "2026-12-12T18:00:00Z"
  }

  assert {
    condition     = output.ttl == "2026-12-12T18:00:00Z"
    error_message = "E04: an RFC 3339 UTC ttl must plan"
  }
}

run "e20_files_bucket_endpoint" {
  command = plan

  assert {
    condition     = alltrue([aws_s3_bucket_public_access_block.files.block_public_acls, aws_s3_bucket_public_access_block.files.block_public_policy, aws_s3_bucket_public_access_block.files.ignore_public_acls, aws_s3_bucket_public_access_block.files.restrict_public_buckets])
    error_message = "E20: files bucket must block all public access"
  }

  assert {
    condition     = one(one(aws_s3_bucket_server_side_encryption_configuration.files.rule).apply_server_side_encryption_by_default).sse_algorithm == "AES256"
    error_message = "E20: files bucket must use SSE"
  }

  assert {
    condition     = one(aws_s3_bucket_ownership_controls.files.rule).object_ownership == "BucketOwnerEnforced"
    error_message = "E20: files bucket must enforce bucket-owner ownership"
  }

  assert {
    condition     = aws_vpc_endpoint.s3.vpc_endpoint_type == "Gateway" && contains(aws_vpc_endpoint.s3.route_table_ids, aws_route_table.private.id)
    error_message = "E20: S3 gateway endpoint on the private route table"
  }
}

run "e21_security_group_ingress" {
  command = plan

  assert {
    condition     = length([for r in concat([aws_vpc_security_group_ingress_rule.alb_http, aws_vpc_security_group_ingress_rule.ecs_from_alb, aws_vpc_security_group_ingress_rule.rds_from_ecs, aws_vpc_security_group_ingress_rule.rds_from_bastion], aws_vpc_security_group_ingress_rule.alb_https, aws_vpc_security_group_ingress_rule.bastion_nat_from_vpc) : r if r.security_group_id == aws_security_group.ecs.id]) == 1 && aws_vpc_security_group_ingress_rule.ecs_from_alb.security_group_id == aws_security_group.ecs.id
    error_message = "E21: the ECS SG has exactly one ingress rule"
  }

  assert {
    condition     = aws_vpc_security_group_ingress_rule.ecs_from_alb.from_port == 32768 && aws_vpc_security_group_ingress_rule.ecs_from_alb.to_port == 65535 && aws_vpc_security_group_ingress_rule.ecs_from_alb.referenced_security_group_id == aws_security_group.alb.id && aws_vpc_security_group_ingress_rule.ecs_from_alb.cidr_ipv4 == null
    error_message = "E21: ECS ingress must be 32768-65535 from the ALB SG only"
  }

  assert {
    condition     = aws_vpc_security_group_ingress_rule.alb_http.from_port == 80 && aws_vpc_security_group_ingress_rule.alb_http.cidr_ipv4 == "0.0.0.0/0" && aws_vpc_security_group_ingress_rule.alb_http.security_group_id == aws_security_group.alb.id
    error_message = "E21: ALB SG port 80 from 0.0.0.0/0"
  }
}
