/*[- 按已登记的菜单编码或名称定位所属菜单组。
-]*/SELECT pk_menu, menuitemcode, menuitemname
FROM sm_menuitemreg
WHERE COALESCE(dr, 0) = 0 AND (UPPER(menuitemcode) LIKE ? OR UPPER(menuitemname) LIKE ?)
ORDER BY menuitemcode
