# the database sits in private subnets only
resource "aws_db_subnet_group" "this" {
  name       = local.name
  subnet_ids = aws_subnet.private[*].id

  tags = {
    Name = local.name
  }
}

# cheapest single-AZ instance; AWS generates and keeps the master password in Secrets Manager, so it is never in state;
# no deletion protection and no final snapshot by default so that destroy needs no manual step
resource "aws_db_instance" "this" {
  identifier                  = local.name
  engine                      = "postgres"
  engine_version              = var.db_engine_version
  instance_class              = var.db_instance_class
  allocated_storage           = var.db_allocated_storage
  storage_type                = "gp3"
  storage_encrypted           = true
  db_name                     = var.db_name
  username                    = var.db_username
  manage_master_user_password = true
  multi_az                    = false
  publicly_accessible         = false
  db_subnet_group_name        = aws_db_subnet_group.this.name
  vpc_security_group_ids      = [aws_security_group.rds.id]
  backup_retention_period     = 1
  deletion_protection         = false
  skip_final_snapshot         = var.skip_final_snapshot
  final_snapshot_identifier   = "${local.name}-final"
  apply_immediately           = true
  auto_minor_version_upgrade  = true
}
