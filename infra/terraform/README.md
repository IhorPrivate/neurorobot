# Terraform on AWS

Nothing here is applied by CI except through the `infra-up` and `infra-down` workflows. Prices below are list prices (eu-central-1): verify them before relying on them.

## 1. The two stacks
- `bootstrap/` is persistent and nearly free: state bucket `neurorobot-tfstate-<account>`, dumps bucket `neurorobot-dumps-<account>`, the Route53 zone, the GitHub OIDC provider and deploy role, the permission boundaries, the `db-engineer` and `manager` roles and their groups.
- `env/` is everything that costs money per hour (VPC, ECS on EC2, ALB, RDS, bastion). It is created and destroyed as one unit.
- Domain switch: `domain_name = ""` turns every DNS and TLS resource off; the application is then served over plain HTTP on the ALB DNS name. A real domain gives a zone, a certificate and HTTPS.

## 2. Bootstrap once (admin credentials, by hand)
```
cd infra/terraform/bootstrap
printf 'terraform {\n  backend "local" {}\n}\n' > backend_override.tf
terraform init
terraform apply -var domain_name=example.org      # or -var domain_name=
rm backend_override.tf
terraform init -migrate-state -backend-config=bucket=<state_bucket> -backend-config=region=<region>
```
- If the account already has a GitHub OIDC provider, import it before the apply: `terraform import aws_iam_openid_connect_provider.github <arn>`.
- With a domain, set the registrar's name servers to the `name_servers` output; certificate validation in `env` waits until this is done.
- Set the repository variables from the outputs: `AWS_DEPLOY_ROLE_ARN` (`github_deploy_role_arn`), `AWS_REGION`, `TF_STATE_BUCKET` (`state_bucket`), `DOMAIN_NAME` (may be empty), and create the GitHub environment `aws`.

## 3. Up and down
Use the `infra-up` and `infra-down` workflows, or the same commands by hand:
```
cd infra/terraform/env
terraform init -backend-config=bucket=<state_bucket> -backend-config=region=<region>
terraform apply -var domain_name=example.org -var ttl=2026-12-31T18:00:00Z -var image_tag=<sha>
terraform destroy -var domain_name=example.org -var ttl=2026-12-31T18:00:00Z -var image_tag=<sha>
```
`infra-up` creates the ECR repositories and pushes the images before the full apply; see `infra/README.md`.

## 4. What costs money
- While `env` is up, about 2 USD per day: the ECS instance, ALB (hourly and LCU), RDS `db.t4g.micro` with 20 GB, the bastion that is also the NAT instance, public IPv4 addresses (0.005 USD per hour each), the RDS secret, log ingestion and ECR storage. `nat_mode = "gateway"` adds about 1.1 USD per day.
- The ECS instance runs in the AWS default `unlimited` credit mode, so training is never throttled; above its CPU baseline (20 % per vCPU on `t3a.small`) AWS bills surplus credits, about 0.05 USD per vCPU-hour, at most about 0.08 USD per hour of full load (verify on the EC2 pricing page).
- While only `bootstrap` exists: the hosted zone (0.50 USD per month) and a few cents of S3.
- Snapshots a db-engineer takes by hand are not managed by Terraform: they survive `destroy` and are billed until deleted.

## 5. The two IAM principals
Put a human user into `neurorobot-db-engineers` or `neurorobot-managers`; both roles require MFA. Use a CLI profile with `role_arn` and `mfa_serial`.
- db-engineer reaches the database only through the bastion, with the password from `db_secret_arn`:
```
aws ssm start-session --target <bastion_instance_id> \
  --document-name AWS-StartPortForwardingSessionToRemoteHost \
  --parameters host=<db_address>,portNumber=5432,localPortNumber=5432
```
- manager creates users inside its boundary, attaches only the policies listed in `manager_attachable_policies` and adds them to `neurorobot-viewers`:
```
aws iam create-user --path /neurorobot/users/ --user-name <n> --permissions-boundary <manager_boundary_arn>
aws iam attach-user-policy --user-name <n> --policy-arn arn:aws:iam::aws:policy/ReadOnlyAccess
aws iam add-user-to-group --group-name neurorobot-viewers --user-name <n>
```
- `neurorobot-viewers` carries only the manager's own read list (no S3 object, secret or parameter reads), because the manager can add any IAM user to it.
- Create the engineers' own users at path `/`, outside the manager's reach.
- The env state holds the generated admin password and recovery pepper in clear; only principals that may read `neurorobot-tfstate-<account>` objects (the admin and the deploy role) can see them.
- RDS rotates the managed database secret every 7 days and the backend reads it only at start: restart the backend service after a rotation, or keep an environment for less than a week.

## 6. Complete removal of bootstrap
```
cd infra/terraform/bootstrap
terraform apply -var domain_name=example.org -var state_bucket_force_destroy=true
printf 'terraform {\n  backend "local" {}\n}\n' > backend_override.tf
terraform init -migrate-state -force-copy
terraform destroy -var domain_name=example.org
rm backend_override.tf
```
Destroy `env` first; the state bucket holds its state. Before the destroy, delete the users the manager created (they carry the manager boundary) and empty the three groups, or it stops with `DeleteConflict`.
