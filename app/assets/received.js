(function readReceivedDeliveries() {
  'use strict';
  // Only inspect visible received shipment cards on the selected Cainiao page.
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
  let skipped = 0, pending = false;
  for (const group of document.querySelectorAll('.express-list')) {
    if (!visible(group)) continue;
    const heading = value(group.querySelector('.list-title'), 20);
    if (heading === '待收包裹') pending = true;
    if (heading !== '已收包裹') continue;
    for (const card of group.querySelectorAll('.list-item')) {
      if (!visible(card)) continue;
      if (rows.length >= 100) { skipped++; continue; }
      const detail = card.querySelector('.express-info_detail');
      if (!detail || !visible(detail)) { skipped++; continue; }
      let carrier = '', bill = '', route = '', signed = '';
      for (const line of detail.children) {
        const field = value(line, 96);
        if (!field) continue;
        if (/^快递单号\s*[:：]/.test(field)) {
          bill = field.replace(/^快递单号\s*[:：]\s*/, '').trim();
        } else if (/^快递公司\s*[:：]/.test(field)) {
          carrier = field.replace(/^快递公司\s*[:：]\s*/, '').trim();
        } else if (/^签收时间\s*[:：]/.test(field)) {
          signed = field.replace(/^签收时间\s*[:：]\s*/, '').trim();
        } else if (!bill) {
          const m = field.match(/^([^:：]{1,24}?)\s*[:：]\s*([A-Za-z0-9]{8,30})$/);
          if (m) {
            const left = m[1].trim();
            bill = m[2];
            if (!carrier && !/^(?:运单号|快递单号|单号)$/.test(left)) carrier = left;
          } else if (!route) {
            route = field;
          }
        } else if (!route) {
          route = field;
        }
      }
      if (!/^[A-Za-z0-9]{8,30}$/.test(bill)) { skipped++; continue; }
      const desc = signed ? ('签收时间 ' + signed + (route ? ' · ' + route : '')) : route;
      rows.push([bill, carrier.slice(0, 24), value(card.querySelector('.express-info_title'), 40), desc.slice(0, 96), signed.slice(0, 24)]);
    }
  }
  const pullUp = document.querySelector('.pullUp');
  const more = visible(pullUp);
  const loading = more && /\bloading\b/.test(pullUp.className);
  if (rows.length || skipped) return {state:'list', rows, skipped, more, loading};
  if (pending || visible(document.querySelector('.express-list_empty'))) return {state:'empty', more, loading};
  return {state:'pending'};
})()
