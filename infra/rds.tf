resource "aws_db_subnet_group" "main" {
  name       = local.name
  subnet_ids = [for s in aws_subnet.private_db : s.id]
}

resource "aws_db_instance" "main" {
  identifier     = local.name
  engine         = "postgres"
  engine_version = "18"
  instance_class = "db.t4g.micro"

  storage_type      = "gp3"
  allocated_storage = 20
  storage_encrypted = true

  db_name  = "raisetimeline"
  username = "raisetimeline"
  # write-only 引数なので state に残らない
  password_wo         = ephemeral.random_password.db.result
  password_wo_version = var.secrets_version

  db_subnet_group_name   = aws_db_subnet_group.main.name
  vpc_security_group_ids = [aws_security_group.db.id]
  publicly_accessible    = false
  multi_az               = false

  # 時刻は UTC。バックアップは 3:00〜、メンテナンスは月曜 4:00〜（日本時間）
  backup_retention_period = 7
  backup_window           = "18:00-18:30"
  maintenance_window      = "sun:19:00-sun:19:30"

  deletion_protection = var.db_deletion_protection
  # 学習用の環境なので、削除するときに最後のスナップショットは残さない
  skip_final_snapshot = true
}
