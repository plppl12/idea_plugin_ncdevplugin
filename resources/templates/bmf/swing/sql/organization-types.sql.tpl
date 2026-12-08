/*[- 读取 NC65 组织类型字典，保存注册表所用的组织类型主键。
-]*/SELECT pk_orgtype, code, displayname
FROM org_orgtype
WHERE COALESCE(dr, 0) = 0 AND (UPPER(code) LIKE ? OR UPPER(displayname) LIKE ?)
ORDER BY code
