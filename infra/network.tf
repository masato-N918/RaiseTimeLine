locals {
  name = "raisetimeline"

  # CloudFront の VPC オリジンは apne1-az3 に対応していないため、AZ を固定する（1a・1c は対象外ではない）
  azs = {
    a = { zone = "${var.region}a", index = 1 }
    c = { zone = "${var.region}c", index = 2 }
  }
}

resource "aws_vpc" "main" {
  cidr_block           = "10.0.0.0/16"
  enable_dns_support   = true
  enable_dns_hostnames = true

  tags = { Name = local.name }
}

# デフォルトのセキュリティグループは誤って使われないよう、ルールを空にする
resource "aws_default_security_group" "main" {
  vpc_id = aws_vpc.main.id
}

# CloudFront の VPC オリジンを使うためにも必要（オリジンへの通信には使われない）
resource "aws_internet_gateway" "main" {
  vpc_id = aws_vpc.main.id

  tags = { Name = local.name }
}

# Fargate を置く。NAT Gateway を使わず、パブリック IP で ECR・CloudWatch Logs などへ出る
resource "aws_subnet" "public" {
  for_each = local.azs

  vpc_id            = aws_vpc.main.id
  availability_zone = each.value.zone
  cidr_block        = cidrsubnet(aws_vpc.main.cidr_block, 8, each.value.index)

  tags = { Name = "${local.name}-public-${each.key}" }
}

# 内部 ALB を置く
resource "aws_subnet" "private_app" {
  for_each = local.azs

  vpc_id            = aws_vpc.main.id
  availability_zone = each.value.zone
  cidr_block        = cidrsubnet(aws_vpc.main.cidr_block, 8, 10 + each.value.index)

  tags = { Name = "${local.name}-private-app-${each.key}" }
}

# RDS を置く
resource "aws_subnet" "private_db" {
  for_each = local.azs

  vpc_id            = aws_vpc.main.id
  availability_zone = each.value.zone
  cidr_block        = cidrsubnet(aws_vpc.main.cidr_block, 8, 20 + each.value.index)

  tags = { Name = "${local.name}-private-db-${each.key}" }
}

resource "aws_route_table" "public" {
  vpc_id = aws_vpc.main.id

  route {
    cidr_block = "0.0.0.0/0"
    gateway_id = aws_internet_gateway.main.id
  }

  tags = { Name = "${local.name}-public" }
}

resource "aws_route_table_association" "public" {
  for_each = aws_subnet.public

  subnet_id      = each.value.id
  route_table_id = aws_route_table.public.id
}

# インターネットへの経路を持たない
resource "aws_route_table" "private" {
  vpc_id = aws_vpc.main.id

  tags = { Name = "${local.name}-private" }
}

resource "aws_route_table_association" "private_app" {
  for_each = aws_subnet.private_app

  subnet_id      = each.value.id
  route_table_id = aws_route_table.private.id
}

resource "aws_route_table_association" "private_db" {
  for_each = aws_subnet.private_db

  subnet_id      = each.value.id
  route_table_id = aws_route_table.private.id
}

# タスクから S3 へはインターネットを通らない（Gateway 型は無料）
resource "aws_vpc_endpoint" "s3" {
  vpc_id            = aws_vpc.main.id
  service_name      = "com.amazonaws.${var.region}.s3"
  vpc_endpoint_type = "Gateway"
  route_table_ids   = [aws_route_table.public.id]

  tags = { Name = "${local.name}-s3" }
}
