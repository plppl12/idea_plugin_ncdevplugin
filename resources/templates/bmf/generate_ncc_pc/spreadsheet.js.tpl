export function readWorkbook(file, loaded, failed) {
    if (!file || !/\.xlsx$/i.test(file.name) || file.size > 8 * 1024 * 1024) {
        failed('请选择不超过 8 MiB 的 .xlsx 文件');
        return;
    }
    const reader = new FileReader();
    reader.onerror = () => failed('读取 Excel 文件失败');
    reader.onload = () => loaded(reader.result.split(',')[1]);
    reader.readAsDataURL(file);
}

export function downloadWorkbook(encoded, name) {
    const content = Uint8Array.from(window.atob(encoded), char => char.charCodeAt(0));
    const blob = new Blob([content], { type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' });
    const url = URL.createObjectURL(blob);
    const anchor = document.createElement('a');
    anchor.href = url;
    anchor.download = name + '.xlsx';
    document.body.appendChild(anchor);
    anchor.click();
    anchor.remove();
    window.setTimeout(() => URL.revokeObjectURL(url), 1000);
}
