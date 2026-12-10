# the bastion is also the NAT instance (a NAT gateway costs more than the whole bastion); no SSH, access is SSM only
# bastion_instance_type must stay a Graviton type because the AMI is arm64
resource "aws_instance" "bastion" {
  ami                         = data.aws_ssm_parameter.bastion_ami.insecure_value
  instance_type               = var.bastion_instance_type
  subnet_id                   = aws_subnet.public[0].id
  vpc_security_group_ids      = [aws_security_group.bastion.id]
  iam_instance_profile        = aws_iam_instance_profile.bastion.name
  associate_public_ip_address = true
  source_dest_check           = false
  user_data_replace_on_change = true

  user_data = templatefile("${path.module}/templates/bastion-user-data.sh.tftpl", {
    nat_enabled = var.nat_mode == "instance"
  })

  metadata_options {
    http_tokens                 = "required"
    http_put_response_hop_limit = 1
  }

  tags = {
    Name = "${local.name}-bastion"
    role = "bastion"
  }

  # a newer AL2023 image must not replace the live NAT instance on a second apply
  lifecycle {
    ignore_changes = [ami]
  }
}
