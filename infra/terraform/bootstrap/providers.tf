provider "aws" {
  region = var.aws_region

  default_tags {
    tags = {
      app        = var.app
      env        = "bootstrap"
      managed_by = "terraform"
    }
  }
}
