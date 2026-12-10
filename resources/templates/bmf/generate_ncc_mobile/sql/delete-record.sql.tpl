/*[- 在线重发时在同一事务中清理一条生成器拥有的注册记录。
-]*/DELETE FROM [(${target.table})] WHERE [(${target.key})]
