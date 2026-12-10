# Rows B01-B03: state and dumps buckets, the domain switch of the hosted zone, input validation.

mock_provider "aws" {
  override_during = plan
  source          = "./tests/mocks"
}

variables {
  domain_name = ""
}

run "b01_buckets" {
  command = plan

  variables {
    dump_retention_days = 30
  }

  assert {
    condition     = one(aws_s3_bucket_versioning.state.versioning_configuration).status == "Enabled"
    error_message = "B01: state bucket versioning must be Enabled"
  }

  assert {
    condition     = one(one(aws_s3_bucket_server_side_encryption_configuration.state.rule).apply_server_side_encryption_by_default).sse_algorithm == "AES256"
    error_message = "B01: state bucket must use SSE AES256"
  }

  assert {
    condition     = alltrue([aws_s3_bucket_public_access_block.state.block_public_acls, aws_s3_bucket_public_access_block.state.block_public_policy, aws_s3_bucket_public_access_block.state.ignore_public_acls, aws_s3_bucket_public_access_block.state.restrict_public_buckets])
    error_message = "B01: state bucket must block all public access"
  }

  assert {
    condition     = aws_s3_bucket.state.force_destroy == false
    error_message = "B01: state bucket force_destroy must default to false"
  }

  assert {
    condition     = one(aws_s3_bucket_lifecycle_configuration.dumps.rule).id == "expire-dumps"
    error_message = "B01: dumps lifecycle rule must be named expire-dumps"
  }

  assert {
    condition     = one(one(aws_s3_bucket_lifecycle_configuration.dumps.rule).filter).prefix == "dumps/"
    error_message = "B01: dumps lifecycle rule must filter on the dumps/ prefix"
  }

  assert {
    condition     = one(one(aws_s3_bucket_lifecycle_configuration.dumps.rule).expiration).days == var.dump_retention_days && var.dump_retention_days == 30
    error_message = "B01: dumps expire after var.dump_retention_days (30 in this run)"
  }
}

run "b02_domain_switch_a" {
  command = plan

  assert {
    condition     = length(aws_route53_zone.this) == 0
    error_message = "B02: no hosted zone without a domain"
  }

  assert {
    condition     = output.hosted_zone_id == ""
    error_message = "B02: hosted_zone_id must be empty without a domain"
  }

  assert {
    condition     = length(output.name_servers) == 0
    error_message = "B02: name_servers must be empty without a domain"
  }
}

run "b02_domain_switch_b" {
  command = plan

  variables {
    domain_name = "example.org"
  }

  assert {
    condition     = length(aws_route53_zone.this) == 1
    error_message = "B02: exactly one hosted zone with a domain"
  }

  assert {
    condition     = aws_route53_zone.this[0].name == "example.org"
    error_message = "B02: the zone must be named after domain_name"
  }
}

run "b03_validation_a" {
  command         = plan
  expect_failures = [var.domain_name]

  variables {
    domain_name = "Bad_Domain"
  }
}

run "b03_validation_b" {
  command         = plan
  expect_failures = [var.app]

  variables {
    app = "Neuro Robot"
  }
}
