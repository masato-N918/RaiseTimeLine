# 内部 ALB。インターネットには公開せず、CloudFront の VPC オリジンからだけ受け付ける
resource "aws_lb" "main" {
  name                       = local.name
  internal                   = true
  load_balancer_type         = "application"
  security_groups            = [aws_security_group.alb.id]
  subnets                    = [for s in aws_subnet.private_app : s.id]
  drop_invalid_header_fields = true
}

resource "aws_lb_target_group" "backend" {
  name        = "${local.name}-backend"
  vpc_id      = aws_vpc.main.id
  target_type = "ip"
  protocol    = "HTTP"
  port        = 8080

  # 入れ替えのとき、処理中のリクエストが終わるのを待つ時間
  deregistration_delay = 30

  health_check {
    path                = "/actuator/health"
    matcher             = "200"
    interval            = 15
    timeout             = 5
    healthy_threshold   = 2
    unhealthy_threshold = 4
  }
}

# TLS は CloudFront で終端する。ここまでは VPC オリジンの非公開の経路を通る
resource "aws_lb_listener" "http" {
  load_balancer_arn = aws_lb.main.arn
  protocol          = "HTTP"
  port              = 80

  default_action {
    type             = "forward"
    target_group_arn = aws_lb_target_group.backend.arn
  }
}
