# -*- coding: utf-8 -*-
"""
把官方 UAP-STUDIO 的 Velocity(.vm) 模板转换成 Thymeleaf TEXT 模式模板(.tpl)。

Velocity -> Thymeleaf TEXT 语法映射：
  ${var}                          -> [(${var})]
  $var / $obj.prop                -> [(${var})] / [(${obj.prop})]
  #if(cond) ... #end              -> [# th:if="cond"] ... [/]
  #if(cond) ... #else ... #end    -> [# th:if="cond"] ... [/][# th:unless="cond"] ... [/]
  #foreach($x in ${list}) ... #end-> [# th:each="x : ${list}"] ... [/]

注意：Thymeleaf 的 th:if 中布尔变量非 null 即真，与 Velocity 语义基本一致；
条件里的 ${var} 保留 ${} 形式（属性内部本身就是表达式）。
"""
import os
import re
import sys

SRC = sys.argv[1] if len(sys.argv) > 1 else r'E:\projects\idea_plugin_ncdevplugin\resources\templates\bmf\official_nc6'
DST = sys.argv[2] if len(sys.argv) > 2 else SRC

# 保护：这些字面量里的 $ 不是变量
def protect_literals(text):
    # Java/XML 中的 ${...} 全是 Velocity 变量，无需保护；仅 "$" 出现在普通文本时按变量处理。
    return text


def expr_to_thymeleaf(expr):
    """把 Velocity 条件表达式转成 Thymeleaf 表达式（保留 ${} 形式）。"""
    expr = expr.strip()
    # th:if="..." 属性内不能再出现双引号，字符串字面量改用单引号（OGNL 同样支持）。
    expr = expr.replace('"', "'")
    # $BAEHpara.itemList.size() > 0  ->  ${BAEHpara.itemList.size()} > 0
    # 给裸 $var（非 ${var}）补花括号
    def bare(m):
        return '${' + m.group(1) + '}'
    expr = re.sub(r'\$([A-Za-z_][A-Za-z0-9_.]*(?:\(\))?)', bare, expr)
    # 形如 ${x}() 修正
    expr = expr.replace('}()', '()}')
    # Java getter 方法调用 -> OGNL 属性访问：getBeforeRules() -> beforeRules
    expr = re.sub(r'\.get([A-Z])([A-Za-z0-9_]*)\(\)', lambda m: '.' + m.group(1).lower() + m.group(2), expr)
    expr = re.sub(r'\.is([A-Z])([A-Za-z0-9_]*)\(\)', lambda m: '.' + m.group(1).lower() + m.group(2), expr)
    return expr


def inline_refs(line):
    """转换行内变量引用：${x} 和 $x -> [(${x})]。"""
    # 先处理 ${...}，用占位符保护，避免被后续的裸 $ 规则重复转换。
    holders = []
    def hold_brace(m):
        holders.append('[(${' + m.group(1) + '})]')
        return '\x00HOLD%d\x00' % (len(holders) - 1)
    line = re.sub(r'\$\{([A-Za-z_][A-Za-z0-9_.]*)\}', hold_brace, line)
    # 再处理裸 $x / $x.y / $x.y()（foreach 循环变量或 Velocity 属性/方法）。
    line = re.sub(r'\$([A-Za-z_][A-Za-z0-9_.]*(?:\(\))?)',
                  lambda m: '[(${' + m.group(1) + '})]', line)
    # 还原占位符。
    for idx, val in enumerate(holders):
        line = line.replace('\x00HOLD%d\x00' % idx, val)
    # Java getter 方法调用 -> OGNL 属性访问（对 [(${...})] 内联表达式同样生效）。
    line = re.sub(r'\.get([A-Z])([A-Za-z0-9_]*)\(\)', lambda m: '.' + m.group(1).lower() + m.group(2), line)
    line = re.sub(r'\.is([A-Z])([A-Za-z0-9_]*)\(\)', lambda m: '.' + m.group(1).lower() + m.group(2), line)
    return line


def convert(text):
    lines = text.split('\n')
    out = []
    # 栈元素: (kind, cond)  kind in ('if','unless','foreach')
    stack = []
    i = 0
    while i < len(lines):
        raw = lines[i]
        stripped = raw.strip()
        indent = raw[:len(raw) - len(raw.lstrip())]

        # #if(cond)
        m = re.match(r'^#if\s*\((.*)\)\s*$', stripped)
        if m:
            cond = expr_to_thymeleaf(m.group(1))
            out.append(indent + '[# th:if="' + cond + '"]')
            stack.append(('if', cond))
            i += 1
            continue

        # #foreach($x in ${list}) 或 #foreach($x in $list)
        m = re.match(r'^#foreach\s*\(\s*\$([A-Za-z_][A-Za-z0-9_]*)\s+in\s+(.+?)\)\s*$', stripped)
        if m:
            var = m.group(1)
            coll = expr_to_thymeleaf(m.group(2))
            # coll 形如 ${list} -> th:each="x : ${list}"
            out.append(indent + '[# th:each="' + var + ' : ' + coll + '"]')
            stack.append(('foreach', None))
            i += 1
            continue

        # #else —— 关闭 if 块，开 unless 块
        if re.match(r'^#else\s*$', stripped):
            if stack and stack[-1][0] == 'if':
                cond = stack[-1][1]
                out.append(indent + '[/]')
                out.append(indent + '[# th:unless="' + cond + '"]')
                stack[-1] = ('unless', cond)
            else:
                out.append(indent + '[/]')
            i += 1
            continue

        # #end
        if re.match(r'^#end\s*$', stripped):
            out.append(indent + '[/]')
            if stack:
                stack.pop()
            i += 1
            continue

        # 行内指令：一行里同时含 #if / #else / #end（如 <property ...>#if(...)</property>）
        # 先把行内 #if(...) 转成 [# th:if="..."]，#else 转 unless，#end 转 [/]
        conv = stripped
        conv = re.sub(r'#if\s*\((.*?)\)', lambda mm: '[# th:if="' + expr_to_thymeleaf(mm.group(1)) + '"]', conv)
        conv = re.sub(r'#foreach\s*\(\s*\$([A-Za-z_][A-Za-z0-9_]*)\s+in\s+(.+?)\)',
                      lambda mm: '[# th:each="' + mm.group(1) + ' : ' + expr_to_thymeleaf(mm.group(2)) + '"]', conv)
        conv = conv.replace('#else', '[/][# th:unless="' + (stack[-1][1] if stack and stack[-1][0] in ('if','unless') else 'true') + '"]')
        conv = conv.replace('#end', '[/]')
        # 行内变量引用
        conv = inline_refs(conv)
        out.append(indent + conv)
        i += 1

    return '\n'.join(out)


converted = 0
for root, dirs, files in os.walk(SRC):
    for name in files:
        if not name.endswith('.vm'):
            continue
        src_path = os.path.join(root, name)
        rel = os.path.relpath(src_path, SRC)
        dst_path = os.path.join(DST, rel[:-3] + '.tpl')
        with open(src_path, 'r', encoding='utf-8') as f:
            text = f.read()
        result = convert(text)
        os.makedirs(os.path.dirname(dst_path), exist_ok=True)
        with open(dst_path, 'w', encoding='utf-8') as f:
            f.write(result)
        converted += 1

print('转换模板数：', converted)
