terraform {
  required_version = ">= 1.11"

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 6.0"
    }
    random = {
      source  = "hashicorp/random"
      version = "~> 3.7"
    }
  }

  # bucket and region are given at init (-backend-config), so the code names no account
  backend "s3" {
    key          = "env/demo/terraform.tfstate"
    use_lockfile = true
    encrypt      = true
  }
}
