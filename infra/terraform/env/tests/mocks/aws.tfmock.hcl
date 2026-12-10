# Shared mock data of the env plan tests; no AWS credentials are needed.
mock_data "aws_caller_identity" {
  defaults = {
    account_id = "123456789012"
    arn        = "arn:aws:iam::123456789012:root"
    user_id    = "AIDATEST"
  }
}

mock_data "aws_partition" {
  defaults = {
    partition  = "aws"
    dns_suffix = "amazonaws.com"
  }
}

mock_data "aws_availability_zones" {
  defaults = {
    names    = ["eu-central-1a", "eu-central-1b"]
    zone_ids = ["euc1-az2", "euc1-az3"]
  }
}

mock_data "aws_ssm_parameter" {
  defaults = {
    insecure_value = "ami-0123456789abcdef0"
    value          = "ami-0123456789abcdef0"
  }
}

mock_data "aws_route53_zone" {
  defaults = {
    zone_id = "Z0TEST"
    name    = "example.org"
  }
}

mock_resource "aws_db_instance" {
  defaults = {
    address = "neurorobot-demo.test.eu-central-1.rds.amazonaws.com"
    port    = 5432

    master_user_secret = [
      {
        secret_arn    = "arn:aws:secretsmanager:eu-central-1:123456789012:secret:rds!db-test"
        secret_status = "active"
        kms_key_id    = ""
      },
    ]
  }
}

mock_resource "aws_lb" {
  defaults = {
    dns_name = "neurorobot-demo-1.eu-central-1.elb.amazonaws.com"
    arn      = "arn:aws:elasticloadbalancing:eu-central-1:123456789012:loadbalancer/app/neurorobot-demo/0123456789abcdef"
  }
}

mock_resource "aws_ecr_repository" {
  defaults = {
    repository_url = "123456789012.dkr.ecr.eu-central-1.amazonaws.com/test"
  }
}

mock_resource "aws_acm_certificate" {
  defaults = {
    arn = "arn:aws:acm:eu-central-1:123456789012:certificate/00000000-0000-0000-0000-000000000000"

    domain_validation_options = [
      {
        domain_name           = "example.org"
        resource_record_name  = "_x.example.org."
        resource_record_type  = "CNAME"
        resource_record_value = "_y.acm-validations.aws."
      },
    ]
  }
}

mock_resource "aws_acm_certificate_validation" {
  defaults = {
    certificate_arn = "arn:aws:acm:eu-central-1:123456789012:certificate/00000000-0000-0000-0000-000000000000"
  }
}

# an unset key_name is computed in the provider schema, so "" stands for "no key pair" (row E07)
mock_resource "aws_instance" {
  defaults = {
    id                           = "i-0test"
    primary_network_interface_id = "eni-0test"
    key_name                     = ""
  }
}

# an unset launch_type is computed in the provider schema, so "" stands for "unset" (row E08)
mock_resource "aws_ecs_service" {
  defaults = {
    launch_type = ""
  }
}
