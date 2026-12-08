/*[- IDEA 本地连接条目，记录用户名和初始内省范围。能识别方言时写 dbms。
-]*/<data-source name="[(${name})]" uuid="[(${id})]">
    <database-info product="" version="" jdbc-version="" driver-name="" driver-version=""[# th:if="${hasDbms}"] dbms="[(${dbms})]"[/]/>
    <secret-storage>master_key</secret-storage>
    <first-sync>true</first-sync>
    <user-name>[(${user})]</user-name>
    <schema-mapping>
        <introspection-scope>
            <node kind="schema" negative="1"/>
        </introspection-scope>
    </schema-mapping>
</data-source>
