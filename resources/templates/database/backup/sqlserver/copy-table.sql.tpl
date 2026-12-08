/*[- SQL Server 用 SELECT INTO 创建含数据的备份表。
-]*/SELECT * INTO [(${backup})] FROM [(${table})]
