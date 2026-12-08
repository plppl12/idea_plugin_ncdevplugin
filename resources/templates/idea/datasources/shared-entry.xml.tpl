/*[- IDEA 共享连接条目，存放驱动、连接 URL 和备注。写入前对值作 XML 转义。
-]*/<data-source source="LOCAL" uuid="[(${id})]" name="[(${name})]">
    <driver-ref>[(${driverRef})]</driver-ref>
    <synchronize>true</synchronize>
    <remarks>[(${remarks})]</remarks>
    <jdbc-driver>[(${driverClass})]</jdbc-driver>
    <jdbc-url>[(${url})]</jdbc-url>
    <working-dir>$ProjectFileDir$</working-dir>
</data-source>
