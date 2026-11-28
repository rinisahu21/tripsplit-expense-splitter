create table if not exists users(id bigint auto_increment primary key, name varchar(60) not null unique);
create table if not exists trips(id bigint auto_increment primary key, name varchar(100), days int default 1, budget double default 0, code varchar(10) unique);
create table if not exists members(trip bigint, usr bigint, primary key(trip,usr));
create table if not exists expenses(id bigint auto_increment primary key, trip bigint, paid_by bigint, title varchar(200), amount double, category varchar(30), split varchar(500), dt varchar(20), cuid varchar(64) unique);
create table if not exists settlements(id bigint auto_increment primary key, trip bigint, frm bigint, tto bigint, amount double);
create table if not exists notifications(id bigint auto_increment primary key, usr bigint, trip bigint, msg varchar(500));
