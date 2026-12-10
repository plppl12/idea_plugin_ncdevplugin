/*[- 在线重发时按业务编码反查真实主键，在同一事务中清理。
-]*/DELETE FROM [(${table})] WHERE [(${pk})] IN (SELECT [(${pk})] FROM (SELECT [(${pk})] AS [(${pk})] FROM [(${table})] WHERE [(${where})]) d)