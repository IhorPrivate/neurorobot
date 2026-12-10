locals {
  ec2_assume_role_policy = jsonencode({
    Version = "2012-10-17"

    Statement = [
      {
        Sid       = "Ec2Assume"
        Effect    = "Allow"
        Principal = { Service = "ec2.amazonaws.com" }
        Action    = "sts:AssumeRole"
      }
    ]
  })

  tasks_assume_role_policy = jsonencode({
    Version = "2012-10-17"

    Statement = [
      {
        Sid       = "TasksAssume"
        Effect    = "Allow"
        Principal = { Service = "ecs-tasks.amazonaws.com" }
        Action    = "sts:AssumeRole"
      }
    ]
  })
}

# every role sits under path /app/ with the workload boundary, the only shape the deploy role may create
resource "aws_iam_role" "ecs_instance" {
  name                 = "${local.name}-ecs-instance"
  path                 = "/${var.app}/"
  permissions_boundary = local.workload_boundary_arn
  assume_role_policy   = local.ec2_assume_role_policy
}

resource "aws_iam_role_policy_attachment" "ecs_instance_ecs" {
  role       = aws_iam_role.ecs_instance.name
  policy_arn = "arn:${local.partition}:iam::aws:policy/service-role/AmazonEC2ContainerServiceforEC2Role"
}

resource "aws_iam_role_policy_attachment" "ecs_instance_ssm" {
  role       = aws_iam_role.ecs_instance.name
  policy_arn = "arn:${local.partition}:iam::aws:policy/AmazonSSMManagedInstanceCore"
}

resource "aws_iam_instance_profile" "ecs_instance" {
  name = "${local.name}-ecs-instance"
  path = "/${var.app}/"
  role = aws_iam_role.ecs_instance.name
}

# the execution role pulls images and writes logs, and reads only the two secrets injected into the tasks
resource "aws_iam_role" "task_execution" {
  name                 = "${local.name}-task-execution"
  path                 = "/${var.app}/"
  permissions_boundary = local.workload_boundary_arn
  assume_role_policy   = local.tasks_assume_role_policy
}

resource "aws_iam_role_policy_attachment" "task_execution" {
  role       = aws_iam_role.task_execution.name
  policy_arn = "arn:${local.partition}:iam::aws:policy/service-role/AmazonECSTaskExecutionRolePolicy"
}

resource "aws_iam_role_policy" "task_execution" {
  name = "read-secrets"
  role = aws_iam_role.task_execution.id

  policy = jsonencode({
    Version = "2012-10-17"

    Statement = [
      {
        Sid      = "ReadDbSecret"
        Effect   = "Allow"
        Action   = ["secretsmanager:GetSecretValue"]
        Resource = [aws_db_instance.this.master_user_secret[0].secret_arn, aws_secretsmanager_secret.app.arn]
      }
    ]
  })
}

# the backend task may touch only the files bucket
resource "aws_iam_role" "backend_task" {
  name                 = "${local.name}-backend-task"
  path                 = "/${var.app}/"
  permissions_boundary = local.workload_boundary_arn
  assume_role_policy   = local.tasks_assume_role_policy
}

resource "aws_iam_role_policy" "backend_task" {
  name = "files-bucket"
  role = aws_iam_role.backend_task.id

  policy = jsonencode({
    Version = "2012-10-17"

    Statement = [
      {
        Sid      = "FilesBucket"
        Effect   = "Allow"
        Action   = ["s3:GetObject", "s3:PutObject", "s3:DeleteObject", "s3:ListBucket"]
        Resource = [aws_s3_bucket.files.arn, "${aws_s3_bucket.files.arn}/*"]
      }
    ]
  })
}

# the bastion is reached through SSM and may write dumps and read the database secret, nothing else
resource "aws_iam_role" "bastion" {
  name                 = "${local.name}-bastion"
  path                 = "/${var.app}/"
  permissions_boundary = local.workload_boundary_arn
  assume_role_policy   = local.ec2_assume_role_policy
}

resource "aws_iam_role_policy_attachment" "bastion_ssm" {
  role       = aws_iam_role.bastion.name
  policy_arn = "arn:${local.partition}:iam::aws:policy/AmazonSSMManagedInstanceCore"
}

resource "aws_iam_role_policy" "bastion" {
  name = "dump-and-secret"
  role = aws_iam_role.bastion.id

  policy = jsonencode({
    Version = "2012-10-17"

    Statement = [
      {
        Sid      = "DumpAndSecret"
        Effect   = "Allow"
        Action   = ["s3:PutObject", "s3:GetObject", "secretsmanager:GetSecretValue"]
        Resource = ["arn:${local.partition}:s3:::${local.dump_bucket}/dumps/*", aws_db_instance.this.master_user_secret[0].secret_arn]
      }
    ]
  })
}

resource "aws_iam_instance_profile" "bastion" {
  name = "${local.name}-bastion"
  path = "/${var.app}/"
  role = aws_iam_role.bastion.name
}
