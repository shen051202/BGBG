(function readPendingDeliveries() {
  'use strict';
  // Only inspect visible shipment cards on the selected Cainiao page.
  if (window.top !== window || location.origin !== 'https://page.cainiao.com' ||
      !/^\/guoguo\/app-myexpress-taobao\/?$/.test(location.pathname)) {
    return {state: 'outside'};
  }
  function visible(node) {
    return !!node && node.getClientRects().length > 0 && getComputedStyle(node).visibility !== 'hidden';
  }
  function value(node, limit) {
    if (!visible(node)) return '';
    const s = node.innerText.replace(/\s+/g, ' ').trim();
    return s.indexOf('{{') !== -1 ? '' : s.slice(0, limit);
  }
  if (Array.from(document.querySelectorAll('iframe[src*="login.m.taobao.com"]')).some(visible))
    return {state: 'login'};
  const rows = [];
  let skipped = 0, received = false;
  for (const group of document.querySelectorAll('.express-list')) {
    if (!visible(group)) continue;
    const heading = value(group.querySelector('.list-title'), 20);
    if (heading === '已收包裹') received = true;
    if (heading !== '待收包裹') continue;
    for (const card of group.querySelectorAll('.list-item')) {
      if (!visible(card)) continue;
      if (rows.length >= 100) { skipped++; continue; }
      const detail = card.querySelector('.express-info_detail');
      if (!detail || !visible(detail)) { skipped++; continue; }
      let carrier = '', bill = '', status = '';
      for (const line of detail.children) {
        const field = value(line, 96);
        if (/^快递单号\s*[:：]/.test(field)) bill = field.replace(/^快递单号\s*[:：]\s*/, '');
        else if (/^快递公司\s*[:：]/.test(field)) carrier = field.replace(/^快递公司\s*[:：]\s*/, '');
        else if (field && !status) status = field;
      }
      if (!/^[A-Za-z0-9]{8,30}$/.test(bill)) { skipped++; continue; }
      rows.push([bill,carrier.slice(0,24),value(card.querySelector('.express-info_title'),40),status]);
    }
  }
  if (rows.length || skipped) return {state:'list', rows, skipped};
  if (received || visible(document.querySelector('.express-list_empty'))) return {state:'empty'};
  return {state:'pending'};
})()
