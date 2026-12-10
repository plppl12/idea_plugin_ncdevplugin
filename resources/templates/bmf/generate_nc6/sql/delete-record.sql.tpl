/*[- 在线重发时按记录主键执行参数化删除，随注册事务提交。
-]*/DELETE FROM [(${table})] WHERE [(${key})] = ?
