variable "app" {
  description = "Application name; prefix of every name in both stacks."
  type        = string
  default     = "neurorobot"

  validation {
    condition     = can(regex("^[a-z][a-z0-9-]{1,20}$", var.app))
    error_message = "app must start with a lowercase letter and contain 2 to 21 lowercase letters, digits or hyphens."
  }
}

variable "aws_region" {
  description = "Region of every resource."
  type        = string
  default     = "eu-central-1"
}

variable "domain_name" {
  description = "Public domain of the application; empty string switches every DNS and TLS resource off."
  type        = string

  validation {
    condition     = var.domain_name == "" || can(regex("^([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}$", var.domain_name))
    error_message = "domain_name must be empty or a lowercase DNS name such as example.org."
  }
}

variable "github_repository" {
  description = "GitHub repository (owner/name) allowed to assume the deploy role."
  type        = string
  default     = "IhorPrivate/neurorobot"
}

variable "github_environment" {
  description = "GitHub environment whose jobs may assume the deploy role."
  type        = string
  default     = "aws"
}

variable "manager_attachable_policies" {
  description = "Managed policy ARNs the manager role may attach to the users it creates."
  type        = list(string)
  default     = ["arn:aws:iam::aws:policy/ReadOnlyAccess"]
}

variable "dump_retention_days" {
  description = "Days after which database dumps expire."
  type        = number
  default     = 90
}

variable "state_bucket_force_destroy" {
  description = "Allow destroying the state bucket together with its objects (complete removal only)."
  type        = bool
  default     = false
}
