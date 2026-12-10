UPDATE bd_billtype
SET isbizflowbill = 'Y'
WHERE pk_billtypecode = [(${billType})]
  AND component = [(${component})]
  AND isapprovebill = 'Y'
  AND COALESCE(dr, 0) = 0
