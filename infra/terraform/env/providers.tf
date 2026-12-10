# default_tags put app, env and ttl on every resource, so the ttl check and cost reports need no per-resource tags
provider "aws" {
  region = var.aws_region

  default_tags {
    tags = {
      app        = var.app
      env        = var.env_name
      managed_by = "terraform"
      ttl        = var.ttl
    }
  }
}
