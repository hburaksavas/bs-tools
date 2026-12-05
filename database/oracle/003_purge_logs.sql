-- Set retention explicitly. Child contents/blocks are deleted via ON DELETE CASCADE.
-- Schedule externally; large histories should be purged in operationally suitable batches.
DELETE FROM MOCK_INVOCATION_LOG WHERE CREATED_AT < SYSTIMESTAMP - NUMTODSINTERVAL(30, 'DAY');
COMMIT;
