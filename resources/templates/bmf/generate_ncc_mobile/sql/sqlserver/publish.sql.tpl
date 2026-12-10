/*[- SQL Server 发布脚本显式开启事务。正文复用标准注册脚本。
-]*/BEGIN TRANSACTION;
[(${script})]