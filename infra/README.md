# Operating the AWS environment

Workflows: `infra-up` (create), `cd` (deploy a new commit), `infra-down` (dump the database, destroy). All logic is in `infra/scripts/`; the workflows only call it. Terraform details: `infra/terraform/README.md`.

## 1. Prerequisites
- `bootstrap` is applied (`infra/terraform/README.md` section 2). Apply it again after feature 18: the deploy role gained one action, `tag:GetResources`, which the leftover check needs. Only the admin can do this.
- Repository variables (Settings, Secrets and variables, Variables; no secret exists): `AWS_DEPLOY_ROLE_ARN`, `AWS_REGION`, `TF_STATE_BUCKET`, `DOMAIN_NAME` (may be empty: the app is then served over HTTP on the load balancer name).
- GitHub environment `aws`: deployment branch `main` only, optionally a required reviewer. Do this once, in GitHub settings.
- While the variables are unset every workflow ends in its `guard` job with a notice, and nothing touches AWS.

## 2. Up
Actions, `infra-up`, input `ttl`: `48h` (default), `<n>h`, `<n>d`, or an RFC 3339 UTC time such as `2026-12-31T18:00:00Z`; at most 168 h ahead (the RDS-managed password rotates every 7 days and the backend reads it only at start). Or:
```
gh workflow run infra-up -f ttl=72h
```
The run creates the ECR repositories first, pushes both images, applies the rest, waits for both services (backend 20 min, frontend 10 min) and checks the public address. The summary shows the URL, the expiry (UTC) and the commit. To extend a live environment, run `infra-up` again with a new `ttl`.

## 3. Deploy
`cd` runs on every push to `main` and by dispatch. The image tag is the commit sha. A red run means one of: the circuit breaker rolled the service back to the previous revision (read the service events printed by the job), a time-out (backend 20 min, frontend 10 min), or the public health check failed. The previous revision keeps serving after a failed deploy; a manual rollback is a revert on `main`. When the environment is down, `cd` prints a notice and deploys nothing.

`infra-up`, `cd` and the destroy part of `infra-down` share the concurrency group `aws-env-demo`: they run one at a time, and a newer pending run replaces an older pending one. If your run was cancelled that way, start it again.

## 4. Migrations rule
Flyway runs when the backend starts, while the old task still serves. Keep every migration backward compatible with the previous release (expand, then contract): the old code runs on the new schema during the rollout and after a rollback. A failed migration rolls back (PostgreSQL DDL is transactional), the circuit breaker reverts the service and `cd` ends red. A non-transactional statement that failed half-way needs `flyway repair` by the db-engineer.

## 5. Down
```
gh workflow run infra-down -f confirm=demo            # add -f force=true to skip a failed dump
```
- Dispatch needs `confirm` equal to `demo`; it runs for any state, so a run on an already destroyed environment still performs the leftover check.
- The schedule runs once a day at 03:17 UTC and destroys only when the `ttl` tag of the cluster `neurorobot-demo` has passed. An environment can therefore outlive its `ttl` by up to a day. `infra-down` can always be started by hand.
- A scheduled run never uses `force`. Steps: dump through the bastion to `s3://<dump bucket>/dumps/demo/<UTC time>.dump`, `terraform destroy`, removal of all task-definition revisions, check that nothing tagged `app=neurorobot, env=demo` is left.

## 6. Failures
- Dump failed (bastion not online in SSM, `pg_dump` older than the server, empty object): the job stops before the destroy. Fix the cause and re-run. Use `force=true` only when the data is not needed or the bastion cannot be repaired.
- Destroy stopped half-way: re-run `infra-down`. The database may be gone already, so the dump then needs `force=true`.
- Leftovers listed: delete those resources by hand, then run `infra-down` again.

## 7. Restore a dump by hand
```
aws s3 cp s3://<dump_bucket>/dumps/demo/<time>.dump dump.dump
aws ssm start-session --target <bastion_instance_id> \
  --document-name AWS-StartPortForwardingSessionToRemoteHost \
  --parameters host=<db_address>,portNumber=5432,localPortNumber=5432
pg_restore --clean --if-exists -h localhost -p 5432 -U <db_username> -d <db_name> dump.dump
```
Use the db-engineer role (`infra/terraform/README.md` section 5) and the password in `db_secret_arn`. Then restart the backend: `aws ecs update-service --cluster neurorobot-demo --service neurorobot-demo-backend --force-new-deployment`.

## 8. First real `infra-up`: what to watch
- R1-I4: `kms:DescribeKey` is enough for the RDS-managed password.
- R1-O1: `ssm:SessionDocumentAccessCheck` and the own-session condition (port forwarding works for the db-engineer).
- R1-O6: (a) a backend deploy needs a second instance for the rollout (scale-in afterwards); (b) `CreateDBSnapshot` under the tag condition at destroy; (c) how long the auto scaling group takes to delete.
- R2-I1: the cold health budget (expected 8 to 10 minutes on a cold `t3a.small`; the waits allow 20 and 10).
- The `pg_dump` major on the bastion must not be lower than the RDS server major (the dump exits with 3 otherwise).

## 9. What stays after `infra-down`
The whole `bootstrap` stack (state and dumps buckets, OIDC provider, roles, groups, hosted zone) and the dumps (expire after 90 days). Hand-made RDS snapshots survive and are billed until deleted; the leftover check only warns about them.
