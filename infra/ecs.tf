resource "aws_cloudwatch_log_group" "backend" {
  name              = "/raisetimeline/backend"
  retention_in_days = 30
}

resource "aws_ecs_cluster" "main" {
  name = local.name
}

resource "aws_ecs_task_definition" "backend" {
  family                   = "${local.name}-backend"
  requires_compatibilities = ["FARGATE"]
  network_mode             = "awsvpc"
  cpu                      = 512
  memory                   = 2048
  execution_role_arn       = aws_iam_role.execution.arn
  task_role_arn            = aws_iam_role.task.arn

  runtime_platform {
    operating_system_family = "LINUX"
    cpu_architecture        = "ARM64"
  }

  container_definitions = jsonencode([{
    name      = "backend"
    image     = "${aws_ecr_repository.backend.repository_url}:${var.image_tag}"
    essential = true

    portMappings = [{ containerPort = 8080, protocol = "tcp" }]

    environment = [
      # 証明書の検証まではしないが、通信は必ず暗号化する
      { name = "DB_URL", value = "jdbc:postgresql://${aws_db_instance.main.endpoint}/${aws_db_instance.main.db_name}?sslmode=require" },
      { name = "DB_USERNAME", value = aws_db_instance.main.username },
      { name = "S3_REGION", value = var.region },
      { name = "S3_BUCKET", value = aws_s3_bucket.images.bucket },
      { name = "IMAGE_BASE_URL", value = "https://${aws_cloudfront_distribution.images.domain_name}" },
      # ALB から先は http なので、アプリから見るとブラウザの Origin（https）は別オリジンになる。許可しないと 403 になる
      { name = "APP_CORS_ALLOWED_ORIGINS_0", value = "https://${aws_cloudfront_distribution.app.domain_name}" },
      # 値を作り直したときに、新しいタスクへ入れ替えるための印（アプリは使わない）
      { name = "SECRETS_VERSION", value = tostring(var.secrets_version) },
    ]

    secrets = [
      { name = "DB_PASSWORD", valueFrom = aws_ssm_parameter.db_password.arn },
      { name = "JWT_SECRET", valueFrom = aws_ssm_parameter.jwt_secret.arn },
    ]

    logConfiguration = {
      logDriver = "awslogs"
      options = {
        awslogs-group         = aws_cloudwatch_log_group.backend.name
        awslogs-region        = var.region
        awslogs-stream-prefix = "backend"
      }
    }
  }])
}

resource "aws_ecs_service" "backend" {
  name            = "backend"
  cluster         = aws_ecs_cluster.main.id
  task_definition = aws_ecs_task_definition.backend.arn
  desired_count   = var.desired_count
  launch_type     = "FARGATE"

  # 新しいタスクが正常になってから古いタスクを止める。起動に失敗したら前の版に戻す
  deployment_minimum_healthy_percent = 100
  deployment_maximum_percent         = 200
  # 0.5 vCPU では起動に 90 秒ほどかかる（ローカルで同じ制限をかけて計測）
  health_check_grace_period_seconds = 300
  wait_for_steady_state             = true

  deployment_circuit_breaker {
    enable   = true
    rollback = true
  }

  network_configuration {
    subnets          = [for s in aws_subnet.public : s.id]
    security_groups  = [aws_security_group.app.id]
    assign_public_ip = true
  }

  load_balancer {
    target_group_arn = aws_lb_target_group.backend.arn
    container_name   = "backend"
    container_port   = 8080
  }

  depends_on = [
    aws_lb_listener.http,
    aws_iam_role_policy.execution_secrets,
    aws_iam_role_policy_attachment.execution,
    aws_iam_role_policy.task_images,
    aws_vpc_security_group_egress_rule.app_to_https,
    aws_vpc_security_group_egress_rule.app_to_db,
    aws_vpc_security_group_ingress_rule.db_from_app,
    aws_vpc_security_group_ingress_rule.app_from_alb,
    aws_vpc_security_group_egress_rule.alb_to_app,
    aws_route_table_association.public,
  ]
}
