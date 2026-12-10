/*[- Oracle 和达梦的注册脚本使用隐式事务开始。
-]*/[# th:each="statement : ${statements}"][(${statement})];
[# th:unless="${statementStat.last}"]
[/][/]COMMIT;
