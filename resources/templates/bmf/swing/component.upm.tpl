/*[- NC65 UPM 远程组件，注册查询接口和实现。
-]*/<?xml version="1.0" encoding="UTF-8"?>
<module name="[(${module})]">
    <public>
        <component priority="0" singleton="true" remote="true" tx="CMT" supportAlias="true">
            <interface>[(${service})]</interface>
            <implementation>[(${implementation})]</implementation>
        </component>
    </public>
</module>
