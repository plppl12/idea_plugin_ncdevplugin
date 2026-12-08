/*[- NC6 菜单编码/上级菜单共用树，表 sm_menuitemreg（NC6 无 NCC 那套菜单项/菜单组表）。
官方层级由 menuitemcode 前缀表达（子级 like '<上级编码>__'，每级两位），故用自连接还原父编码。
列序：1=menuitemcode（树键/回写）、2=menuitemname、3=funcode、4=上级 menuitemcode。
-]*/SELECT DISTINCT m.menuitemcode, m.menuitemname, m.funcode, p.menuitemcode
FROM sm_menuitemreg m
LEFT JOIN sm_menuitemreg p
  ON p.menuitemcode = SUBSTR(m.menuitemcode, 1, LENGTH(m.menuitemcode) - 2)
 AND COALESCE(p.dr, 0) = 0
WHERE COALESCE(m.dr, 0) = 0
  AND (UPPER(m.menuitemcode) LIKE ? OR UPPER(m.menuitemname) LIKE ?)
ORDER BY m.menuitemcode