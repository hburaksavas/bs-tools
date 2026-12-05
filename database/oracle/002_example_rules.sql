-- Optional example data; run once after 001_create_schema.sql. No production endpoint is installed.
SET DEFINE OFF
WHENEVER SQLERROR EXIT SQL.SQLCODE ROLLBACK
DECLARE
    v_rule NUMBER;
    PROCEDURE add_content(p_type VARCHAR2, p_json VARCHAR2) IS
        v_content NUMBER;
    BEGIN
        SELECT SEQ_MOCK_CONTENT.NEXTVAL INTO v_content FROM DUAL;
        INSERT INTO MOCK_CONTENT (ID,RULE_ID,CONTENT_TYPE,BLOCK_COUNT) VALUES (v_content,v_rule,p_type,1);
        INSERT INTO MOCK_DATA_BLOCK (CONTENT_ID,BLOCK_NO,BLOCK_DATA) VALUES (v_content,1,p_json);
    END;
BEGIN
    SELECT SEQ_MOCK_RULE.NEXTVAL INTO v_rule FROM DUAL;
    INSERT INTO MOCK_RULE (ID,RULE_CODE,NAME,TARGET_TYPE,TARGET_NAME,METHOD_NAME,ENABLED,LOG_BODY)
    VALUES (v_rule,'CUSTOMER_BEAN','Customer bean example','BEAN','customerService','findCustomer','Y','Y');
    add_content('TARGET_SIGNATURE','["java.lang.String"]');
    add_content('MATCH','{"path":"$.arguments[0]","operator":"EQ","value":"123"}');
    add_content('RESPONSE','{"customerId":{"$request":"$.arguments[0]"},"name":"Test Customer","status":"ACTIVE"}');

    SELECT SEQ_MOCK_RULE.NEXTVAL INTO v_rule FROM DUAL;
    INSERT INTO MOCK_RULE (ID,RULE_CODE,NAME,TARGET_TYPE,TARGET_NAME,HTTP_METHOD,PATH_PATTERN,ENABLED)
    VALUES (v_rule,'PAYMENT_FEIGN','Feign example','FEIGN','payment-service','POST','/payments','Y');
    add_content('MATCH','{"path":"$.body.amount","operator":"GTE","value":1000}');
    add_content('RESPONSE','{"paymentId":{"$generate":"uuid"},"amount":{"$request":"$.body.amount"},"status":"APPROVED"}');

    SELECT SEQ_MOCK_RULE.NEXTVAL INTO v_rule FROM DUAL;
    INSERT INTO MOCK_RULE (ID,RULE_CODE,NAME,TARGET_TYPE,TARGET_NAME,HTTP_METHOD,PATH_PATTERN,ENABLED)
    VALUES (v_rule,'CUSTOMER_HTTP','Controller example','HTTP_IN','customer-api','GET','/customers/*','Y');
    add_content('RESPONSE','{"name":"Test Customer","status":"ACTIVE"}');
END;
/
COMMIT;
