/*[- 选择 NC65 上级功能。值使用注册表主键。
-]*/SELECT cfunid, funcode, fun_name
FROM sm_funcregister
WHERE COALESCE(dr, 0) = 0 AND (UPPER(funcode) LIKE ? OR UPPER(fun_name) LIKE ?)
ORDER BY funcode
