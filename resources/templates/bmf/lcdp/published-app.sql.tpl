SELECT a.name, a.own_module,
    (SELECT c.code FROM sm_appregister c WHERE c.pk_appregister = a.parent_id AND COALESCE(c.dr, 0) = 0),
    a.orgtypecode, a.funtype,
    (SELECT CASE WHEN COUNT(DISTINCT m.parentcode) = 1 THEN MIN(m.parentcode) END
        FROM sm_appmenuitem m WHERE m.appid = a.pk_appregister AND COALESCE(m.dr, 0) = 0)
FROM sm_appregister a
WHERE UPPER(a.code) = UPPER(?) AND a.mdid = ? AND a.apptype = 1 AND COALESCE(a.dr, 0) = 0
