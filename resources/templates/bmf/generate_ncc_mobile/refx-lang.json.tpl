{
	"[(${lowerCode})]_0001": [(${refNameJson})],
	"[(${lowerCode})]_0002": "编码",
	"[(${lowerCode})]_0003": "名称"[# th:if="${hasExtra}"],[/]
[# th:each="nameJson, iter : ${extraNamesJson}"]	"[(${lowerCode})]_000[(${iter.index + 4})]": [(${nameJson})][# th:if="${not iter.last}"],[/]
[/]}
