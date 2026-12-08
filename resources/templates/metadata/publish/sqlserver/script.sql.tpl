/*[- SQL Server 脚本以 GO 结束批次。
-]*/-- NC MDP 元数据操作 · [(${dialect})] 脚本模式

[# th:each="statement : ${statements}"][(${statement})];
[/]
GO
