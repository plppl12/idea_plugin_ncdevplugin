/*[- 支持无 FROM 的数据库使用 SELECT 条件插入缺失的注册记录。
-]*/INSERT INTO [(${table})] ([(${columns})])
SELECT [(${values})]
WHERE NOT EXISTS (SELECT 1 FROM [(${table})] WHERE [(${key})])