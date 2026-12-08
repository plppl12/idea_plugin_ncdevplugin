SELECT history_data FROM cfy_history
WHERE pk_history = ? AND componentid = ? AND COALESCE(dr, 0) = 0
