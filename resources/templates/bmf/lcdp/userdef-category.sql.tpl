SELECT pk_userdefrule FROM bd_userdefrule
WHERE pk_userdefrule = ? AND parent_id IS NULL AND COALESCE(dr, 0) = 0
