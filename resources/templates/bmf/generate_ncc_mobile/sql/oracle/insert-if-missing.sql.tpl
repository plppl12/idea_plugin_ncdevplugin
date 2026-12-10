/*[- Oracle 和达梦的常量 SELECT 从 dual 读取。
-]*/INSERT INTO [(${table})] ([(${columns})])
SELECT [(${values})] FROM dual
WHERE NOT EXISTS (SELECT 1 FROM [(${table})] WHERE [(${key})])