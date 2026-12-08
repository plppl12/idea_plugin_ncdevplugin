/*[- Oracle 和达梦脚本保留 SQL*Plus 设置，避免替换变量并在出错时回滚。
-]*/-- NC MDP 元数据操作 · [(${dialect})] 脚本模式
SET DEFINE OFF
WHENEVER SQLERROR EXIT SQL.SQLCODE ROLLBACK

[# th:each="statement : ${statements}"][(${statement})];
[/]
COMMIT;
