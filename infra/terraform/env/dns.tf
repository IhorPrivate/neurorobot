# every object here is off without a domain, so no Route53 or ACM cost and no hang on a missing zone
data "aws_route53_zone" "this" {
  count = local.has_domain ? 1 : 0

  name         = var.domain_name
  private_zone = false
}

# create_before_destroy lets a certificate be replaced while the HTTPS listener still uses it
resource "aws_acm_certificate" "this" {
  count = local.has_domain ? 1 : 0

  domain_name       = var.domain_name
  validation_method = "DNS"

  lifecycle {
    create_before_destroy = true
  }
}

# allow_overwrite lets a repeated up/down reuse the validation record name
resource "aws_route53_record" "cert_validation" {
  count = local.has_domain ? 1 : 0

  zone_id         = data.aws_route53_zone.this[0].zone_id
  name            = tolist(aws_acm_certificate.this[0].domain_validation_options)[0].resource_record_name
  type            = tolist(aws_acm_certificate.this[0].domain_validation_options)[0].resource_record_type
  records         = [tolist(aws_acm_certificate.this[0].domain_validation_options)[0].resource_record_value]
  ttl             = 60
  allow_overwrite = true
}

resource "aws_acm_certificate_validation" "this" {
  count = local.has_domain ? 1 : 0

  certificate_arn         = aws_acm_certificate.this[0].arn
  validation_record_fqdns = [aws_route53_record.cert_validation[0].fqdn]

  # the provider waits 75 minutes by default; the deploy role session of the workflow lasts one hour
  timeouts {
    create = "40m"
  }
}

resource "aws_route53_record" "app" {
  count = local.has_domain ? 1 : 0

  zone_id = data.aws_route53_zone.this[0].zone_id
  name    = var.domain_name
  type    = "A"

  alias {
    name                   = aws_lb.this.dns_name
    zone_id                = aws_lb.this.zone_id
    evaluate_target_health = true
  }
}
