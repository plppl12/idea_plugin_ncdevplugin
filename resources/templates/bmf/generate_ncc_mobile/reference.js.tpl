/*[- NCC React 参照组件，按配置生成树、表或树表组合同步查询。
-]*/import React from 'react';
import { high } from 'nc-lightapp-front';

export default function Reference(props) {
    const config = {
        refType: '[(${refType})]',
[# th:if="${grid}"]        queryGridUrl: '[(${endpoint})][(${gridAction})].do',
[/][# th:if="${tree}"]        queryTreeUrl: '[(${endpoint})][(${treeAction})].do',
[/]        columnConfig: [{ name: ['编码', '名称'], code: [ [(${codeColumn})], [(${nameColumn})] ] }]
    };
    return <high.Refer {...config} {...props} />;
}
