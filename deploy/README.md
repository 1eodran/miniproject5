# AWS 배포 (A안: EC2 1대 + CloudFront + 수동 승인 파이프라인 + SNS)

도메인 없이 CloudFront 기본 주소(`https://xxxx.cloudfront.net`)로 HTTPS를 씁니다. 리전은 Supabase와 같은 **ap-southeast-2 (시드니)** 입니다.

```
GitHub(main) ─► CodePipeline: Source → Build(CodeBuild) → Approval ─► SNS re-view-approval ─► 📧 승인자
                                                         └ 승인 → Deploy(CodeDeploy) ─► EC2

사용자 ─https─► CloudFront ─┬ /api/* ─http:8080─► EC2 (Spring Boot, systemd) ─► Supabase DB·Storage
                            └ 기본   ─► S3 (React)            │ 회원가입·완독 (커밋 후)
                                                              ▼
                                                   SNS re-view-events ─► 📧 운영자·팀

CloudWatch 알람 · 파이프라인 실패 ─► SNS re-view-alarms ─► 📧 팀
```

## 이 폴더의 파일

| 파일 | 쓰는 곳 |
|---|---|
| `../buildspec.yml` | 백엔드 CodeBuild: 테스트 → `app.jar` → CodeDeploy 묶음 |
| `../appspec.yml` | CodeDeploy: 중지 → 복사 → 시작 → 헬스체크 |
| `re-view.service` | systemd 서비스 (`/etc/systemd/system`에 복사됨) |
| `scripts/start.sh` | SSM `/re-view/*` → `/etc/re-view.env` 생성 후 서비스 재시작 |
| `scripts/validate.sh` | `/actuator/health`가 200이 될 때까지 최대 2분 대기 |
| `user-data.sh` | EC2 최초 1회: Java 17, CodeDeploy Agent 설치 |
| `cloudfront-spa-rewrite.js` | CloudFront Function: SPA 경로 → `index.html` |
| `frontend/buildspec-*.yml` | 프론트 파이프라인의 Build, Deploy 단계 (CodeBuild에 붙여넣기) |

## 설정 순서

### 1. SSM Parameter Store (SecureString)
`/re-view/DB_URL`, `/re-view/DB_USERNAME`, `/re-view/DB_PASSWORD`, `/re-view/JWT_SECRET`,
`/re-view/SUPABASE_URL`, `/re-view/SUPABASE_SECRET_KEY`, `/re-view/SUPABASE_STORAGE_BUCKET`,
`/re-view/OPENAI_API_KEY` (AI 표지 생성), `/re-view/SNS_TOPIC_ARN` (3번에서 만든 `re-view-events` ARN)

이름의 마지막 부분이 그대로 환경변수 이름이 됩니다.

### 2. IAM Role
| Role | 권한 |
|---|---|
| EC2 (`re-view-ec2`) | `AmazonSSMManagedInstanceCore`, `ssm:GetParametersByPath` (`parameter/re-view`, `parameter/re-view/*`), `sns:Publish` (`re-view-events`만), `s3:GetObject` (파이프라인 아티팩트 버킷: CodeDeploy Agent가 받아감) |
| CodeDeploy | `AWSCodeDeployRole` |
| CodeBuild (백엔드) | 콘솔 기본 Role + `ssm:GetParameters` (`parameter/re-view/*`) |
| CodeBuild (프론트 Deploy) | 콘솔 기본 Role + `s3:ListBucket/PutObject/DeleteObject` (프론트 버킷), `cloudfront:CreateInvalidation` |

### 3. SNS 토픽 3개와 이메일 구독
| 토픽 | 발행하는 곳 | 구독 |
|---|---|---|
| `re-view-approval` | CodePipeline Approval 단계 | 승인자 이메일 |
| `re-view-alarms` | CloudWatch 알람, 파이프라인 알림 규칙 | 팀 이메일 |
| `re-view-events` | Spring (`SnsNotifier`) | 운영자: 필터 `{"eventType": ["MEMBER_SIGNED_UP"]}`<br>팀: 필터 `{"eventType": ["BOOK_COMPLETED"]}` |

구독한 이메일로 온 **Confirm subscription** 링크를 눌러야 메일이 오기 시작합니다.

### 4. EC2
- Amazon Linux 2023, t3.small, 기본 VPC의 퍼블릭 서브넷, **IAM Role `re-view-ec2`를 만들 때 지정**
- User data: `user-data.sh` 내용 붙여넣기
- 태그 `app=re-view` (CodeDeploy 대상 지정용), Elastic IP 연결
- 보안 그룹: 인바운드 8080 ← CloudFront 관리형 prefix list `com.amazonaws.global.cloudfront.origin-facing`, 22번은 열지 않음 (접속은 Session Manager)

### 5. CodeDeploy
애플리케이션 `re-view` (EC2/온프레미스) → 배포 그룹: 태그 `app=re-view`, In-place, `CodeDeployDefault.AllAtOnce`, 실패하면 롤백

### 6. 백엔드 파이프라인 (CodePipeline V2)
1. Source: GitHub (CodeConnections), `aivlestudy/miniproject5`, `main`
2. Build: CodeBuild (Amazon Linux 표준 이미지), 저장소의 `buildspec.yml` 사용
3. **Approval**: Manual approval, SNS 토픽 `re-view-approval`, 코멘트에 확인할 내용 적기
4. Deploy: CodeDeploy `re-view`

파이프라인 서비스 역할에 `re-view-approval` 토픽의 `sns:Publish` 권한이 있는지 확인합니다.
파이프라인 → 알림 규칙: "실패", "승인 필요" 이벤트 → `re-view-alarms`

### 7. S3와 CloudFront
- S3 `re-view-frontend-<고유값>` (퍼블릭 접근 차단 유지)
- CloudFront 배포
  - 오리진 ① S3 (OAC), 오리진 ② EC2 퍼블릭 DNS, HTTP only, 포트 8080, **Response timeout 60초** (AI 표지 `high` 품질이 60초를 넘으면 504: Service Quotas에서 CloudFront 오리진 응답 제한 시간을 최대 180초로 상향 요청)
  - Behavior `/api/*` → ②, `CachingDisabled`, `AllViewerExceptHostHeader`, 모든 HTTP 메서드
  - 기본 Behavior → ①, 압축 켜기, viewer request에 `cloudfront-spa-rewrite.js` 연결
  - Default root object `index.html`, **사용자 정의 오류 응답은 만들지 않음**

### 8. 프론트 파이프라인
Source (`aivlestudy/miniproject4`, `miniproject5` 브랜치) → Build (`frontend/buildspec-build.yml`) → Approval (`re-view-approval`) → Deploy (`frontend/buildspec-deploy.yml`, 환경변수 `FRONTEND_BUCKET`, `DISTRIBUTION_ID`)

### 9. CloudWatch 알람 → `re-view-alarms`
- EC2 `CPUUtilization` > 80% (5분 연속)
- EC2 `StatusCheckFailed` ≥ 1

## 확인
- [ ] 백엔드 파이프라인을 실행하면 승인 메일이 오고, 승인하면 배포됨 (거절하면 기존 버전 유지)
- [ ] `https://xxxx.cloudfront.net`에서 회원가입하면 운영자에게 메일, 완독하면 팀에 메일
- [ ] 새로고침해도 SPA 경로가 열리고, 없는 API 경로는 JSON 404
- [ ] 배포 중 헬스체크가 실패하면 CodeDeploy가 배포 실패로 표시하고 `re-view-alarms` 메일이 옴

## 알려진 제한
- **AI 표지 생성 시간**: Spring은 OpenAI를 최대 180초 기다리지만 CloudFront 기본 제한은 60초입니다. 상향 전에는 `low`, `medium` 품질을 권장합니다.
- CodeBuild 테스트는 팀이 함께 쓰는 Supabase DB에 연결됩니다 (로컬 테스트와 같은 DB).
- EC2 1대 In-place 배포라서 재시작하는 동안 약 20초간 서비스가 중단됩니다.
