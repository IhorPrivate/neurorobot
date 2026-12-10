variable "app" {
  description = "Application name, the prefix of every name and of the bootstrap objects this stack finds by name."
  type        = string
  default     = "neurorobot"
}

variable "env_name" {
  description = "Name of this environment; the stack name is app-env_name."
  type        = string
  default     = "demo"
}

variable "aws_region" {
  description = "AWS region of the environment."
  type        = string
  default     = "eu-central-1"
}

variable "domain_name" {
  description = "Domain served by the ALB (a hosted zone of the same name must exist); empty string switches every DNS and TLS resource off and serves plain HTTP on the ALB name."
  type        = string

  validation {
    condition     = var.domain_name == "" || can(regex("^([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}$", var.domain_name))
    error_message = "domain_name must be empty or a lower-case DNS name such as example.org."
  }
}

variable "ttl" {
  description = "Expiry of the environment as RFC 3339 UTC, read by the infra-down workflow; none disables the check."
  type        = string
  default     = "none"

  validation {
    condition     = var.ttl == "none" || can(regex("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}Z$", var.ttl))
    error_message = "ttl must be none or an RFC 3339 UTC time such as 2026-12-12T18:00:00Z."
  }
}

variable "vpc_cidr" {
  description = "CIDR block of the VPC; subnets are cut from it with cidrsubnet."
  type        = string
  default     = "10.40.0.0/16"
}

variable "nat_mode" {
  description = "How private subnets reach the internet: instance (the bastion is the NAT, cheap) or gateway (managed NAT gateway)."
  type        = string
  default     = "instance"

  validation {
    condition     = contains(["instance", "gateway"], var.nat_mode)
    error_message = "nat_mode must be instance or gateway."
  }
}

variable "ecs_instance_type" {
  description = "Instance type of the ECS container instances (x86_64, the images are built for linux/amd64)."
  type        = string
  default     = "t3a.small"
}

variable "asg_min_size" {
  description = "Minimum number of ECS container instances."
  type        = number
  default     = 1
}

variable "asg_max_size" {
  description = "Maximum number of ECS container instances."
  type        = number
  default     = 2
}

variable "bastion_instance_type" {
  description = "Instance type of the bastion and NAT instance; must stay a Graviton (arm64) type because the AMI is arm64."
  type        = string
  default     = "t4g.nano"
}

variable "db_instance_class" {
  description = "RDS instance class."
  type        = string
  default     = "db.t4g.micro"
}

variable "db_engine_version" {
  description = "PostgreSQL engine version of RDS."
  type        = string
  default     = "18"
}

variable "db_allocated_storage" {
  description = "RDS storage in GB (gp3)."
  type        = number
  default     = 20
}

variable "db_name" {
  description = "Name of the database created in RDS."
  type        = string
  default     = "neurorobot"
}

variable "db_username" {
  description = "Master user of RDS; its password is generated and kept by RDS in Secrets Manager."
  type        = string
  default     = "neurorobot"
}

variable "skip_final_snapshot" {
  description = "Skip the final RDS snapshot on destroy so that destroy needs no manual step."
  type        = bool
  default     = true
}

variable "force_destroy" {
  description = "Let destroy delete a non-empty files bucket and ECR repositories."
  type        = bool
  default     = true
}

variable "image_tag" {
  description = "Tag of the backend and frontend images in ECR (the commit sha pushed by the CD workflow)."
  type        = string
  default     = "latest"
}

variable "backend_memory" {
  description = "Hard memory limit of the backend container in MiB."
  type        = number
  default     = 1024
}

variable "frontend_memory" {
  description = "Hard memory limit of the frontend container in MiB."
  type        = number
  default     = 128
}

variable "backend_extra_environment" {
  description = "Extra non-secret environment variables of the backend container; they win over the defaults."
  type        = map(string)
  default     = {}
}

variable "admin_username" {
  description = "Teacher admin user name passed to the backend as NEUROROBOT_AUTH_ADMIN_USERNAME; the password is generated into Secrets Manager."
  type        = string
  default     = "teacher"
}

variable "log_retention_days" {
  description = "Retention of the CloudWatch log groups in days."
  type        = number
  default     = 7
}
