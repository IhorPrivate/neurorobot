# Rows E13, E14: no Route53 or ACM without a domain; TLS through Route53 and ACM with one.

mock_provider "aws" {
  override_during = plan
  source          = "./tests/mocks"
}

variables {
  domain_name = ""
}

override_resource {
  target          = aws_lb_target_group.backend
  override_during = plan

  values = {
    arn = "arn:aws:elasticloadbalancing:eu-central-1:123456789012:targetgroup/neurorobot-demo-backend/0123456789abcdef"
  }
}

override_resource {
  target          = aws_lb_target_group.frontend
  override_during = plan

  values = {
    arn = "arn:aws:elasticloadbalancing:eu-central-1:123456789012:targetgroup/neurorobot-demo-frontend/0123456789abcdef"
  }
}

# the backend task definition reads the app secret ARN; known at plan only through an override (R1-I3 rows)
override_resource {
  target          = aws_secretsmanager_secret.app
  override_during = plan

  values = {
    arn = "arn:aws:secretsmanager:eu-central-1:123456789012:secret:neurorobot-demo/app-AbCdEf"
  }
}

override_resource {
  target          = aws_lb_listener.http
  override_during = plan

  values = {
    arn = "arn:aws:elasticloadbalancing:eu-central-1:123456789012:listener/app/neurorobot-demo/0123456789abcdef/http"
  }
}

run "e13_no_domain" {
  command = plan

  assert {
    condition     = length(aws_acm_certificate.this) == 0 && length(aws_acm_certificate_validation.this) == 0
    error_message = "E13: no certificate or validation without a domain"
  }

  assert {
    condition     = length(aws_route53_record.cert_validation) == 0 && length(aws_route53_record.app) == 0 && length(data.aws_route53_zone.this) == 0
    error_message = "E13: no Route53 records or zone lookup without a domain"
  }

  assert {
    condition     = length(aws_lb_listener.https) == 0 && length(aws_vpc_security_group_ingress_rule.alb_https) == 0
    error_message = "E13: no HTTPS listener or 443 rule without a domain"
  }

  assert {
    condition     = one(aws_lb_listener.http.default_action).type == "forward" && one(aws_lb_listener.http.default_action).target_group_arn == aws_lb_target_group.frontend.arn
    error_message = "E13: the HTTP listener forwards to the frontend"
  }

  assert {
    condition     = startswith(output.app_url, "http://")
    error_message = "E13: app_url must be plain http without a domain"
  }

  assert {
    condition     = one([for e in jsondecode(aws_ecs_task_definition.backend.container_definitions)[0].environment : e if e.name == "NEUROROBOT_COOKIE_SECURE"]).value == "false"
    error_message = "E13: cookies must not be Secure on plain HTTP"
  }
}

run "e14_domain" {
  command = plan

  variables {
    domain_name = "example.org"
  }

  override_resource {
    target          = aws_lb_listener.https
    override_during = plan

    values = {
      arn = "arn:aws:elasticloadbalancing:eu-central-1:123456789012:listener/app/neurorobot-demo/0123456789abcdef/https"
    }
  }

  assert {
    condition     = length(aws_acm_certificate.this) == 1 && length(aws_acm_certificate_validation.this) == 1 && length(aws_route53_record.cert_validation) == 1 && length(aws_route53_record.app) == 1
    error_message = "E14: certificate, validation and records with a domain"
  }

  assert {
    condition     = length(data.aws_route53_zone.this) == 1 && length(aws_lb_listener.https) == 1 && length(aws_vpc_security_group_ingress_rule.alb_https) == 1
    error_message = "E14: zone lookup, HTTPS listener and 443 rule with a domain"
  }

  assert {
    condition     = one(aws_lb_listener.http.default_action).type == "redirect" && one(one(aws_lb_listener.http.default_action).redirect).status_code == "HTTP_301" && one(one(aws_lb_listener.http.default_action).redirect).port == "443"
    error_message = "E14: the HTTP listener redirects to 443 with HTTP_301"
  }

  assert {
    condition     = aws_lb_listener.https[0].ssl_policy == "ELBSecurityPolicy-TLS13-1-2-2021-06"
    error_message = "E14: HTTPS listener TLS policy"
  }

  assert {
    condition     = aws_lb_listener_rule.backend.listener_arn == aws_lb_listener.https[0].arn
    error_message = "E14: the backend rule must sit on the HTTPS listener"
  }

  assert {
    condition     = output.app_url == "https://example.org"
    error_message = "E14: app_url must be https://example.org"
  }

  assert {
    condition     = one([for e in jsondecode(aws_ecs_task_definition.backend.container_definitions)[0].environment : e if e.name == "NEUROROBOT_COOKIE_SECURE"]).value == "true"
    error_message = "E14: cookies must be Secure over HTTPS"
  }
}
