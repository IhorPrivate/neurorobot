# Hosted zone outlives the env stack so the registrar delegation is done once; absent without a domain.
resource "aws_route53_zone" "this" {
  count = local.has_domain ? 1 : 0

  name = var.domain_name
}
