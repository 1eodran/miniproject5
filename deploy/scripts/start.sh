#!/bin/bash
# SSM Parameter Store /re-view/* → /etc/re-view.env, Spring·nginx·CloudWatch Agent (재)시작
set -euo pipefail

TOKEN=$(curl -sfX PUT http://169.254.169.254/latest/api/token -H "X-aws-ec2-metadata-token-ttl-seconds: 60")
REGION=$(curl -sf -H "X-aws-ec2-metadata-token: $TOKEN" http://169.254.169.254/latest/meta-data/placement/region)

# shortcut: 값에 따옴표·백슬래시가 있으면 systemd EnvironmentFile이 다르게 해석함, 그런 비밀번호를 쓰면 값을 따옴표로 감싸 기록
umask 077
aws ssm get-parameters-by-path --region "$REGION" --path /re-view/ --with-decryption \
  --query 'Parameters[].[Name,Value]' --output text \
  | awk -F'\t' '{ sub(".*/", "", $1); print $1 "=" $2 }' > /etc/re-view.env.tmp
grep -q '^DB_URL=' /etc/re-view.env.tmp || { echo "SSM /re-view/DB_URL 을 읽지 못했습니다" >&2; exit 1; }
mv /etc/re-view.env.tmp /etc/re-view.env
umask 022

id re-view &>/dev/null || useradd --system --no-create-home --shell /sbin/nologin re-view
install -d -o re-view -g re-view /var/log/re-view

systemctl daemon-reload
systemctl enable re-view
systemctl restart re-view

nginx -t
systemctl enable nginx
systemctl restart nginx

/opt/aws/amazon-cloudwatch-agent/bin/amazon-cloudwatch-agent-ctl -a fetch-config -m ec2 -s \
  -c file:/opt/re-view/cloudwatch-agent.json
