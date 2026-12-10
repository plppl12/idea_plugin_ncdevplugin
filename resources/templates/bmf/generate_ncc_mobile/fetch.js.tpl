// 拉单按钮：来源单据类型 [(${sources})]
export const fetchButtons = [
  { code: 'fetch', name: '拉单', area: 'common', group: 'button_secondary' }
];
export const fetchSources = '[(${sources})]'.split(',').filter(Boolean);
