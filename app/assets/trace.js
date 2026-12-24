(function readShipmentTimeline(){
  'use strict';
  if(window !== window.top || location.origin !== 'https://page.cainiao.com' ||
     location.pathname !== '/guoguo/app-myexpress-taobao/express-detail.html') return {state:'outside'};
  const visible = node => node && node.getClientRects().length > 0 &&
    getComputedStyle(node).visibility !== 'hidden' && !node.closest('[v-cloak]');
  const value = (node,limit) => {
    if(!visible(node))return '';
    const text = (node.innerText || '').replace(/\s+/g,' ').trim();
    return text.includes('{{') ? '' : text.slice(0,limit);
  };
  if(Array.from(document.querySelectorAll('iframe[src*="login.m.taobao.com"]')).some(visible))
    return {state:'login'};
  const q = new URL(location.href).searchParams;
  const expected = (q.get('mailNo') || q.get('mail_no') || '').toUpperCase();
  if(!/^[A-Z0-9]{8,30}$/.test(expected))return {state:'outside'};
  // Both templates display the full bill next to the courier. Never use another card's feed.
  const labels = Array.from(document.querySelectorAll('.good-info_number, .cp-info_name')).filter(visible);
  if(!labels.length)return {state:visible(document.querySelector('.feed-empty_text'))?'empty':'pending'};
  const matches = labels.some(l => value(l,100).toUpperCase().split(/[^A-Z0-9*]+/).includes(expected));
  if(!matches)return {state:'mismatch'};
  const rows=[];
  for(const row of document.querySelectorAll('.feed .feed-item')){
    if(!visible(row))continue;
    const message = value(row.querySelector('.feed-item_content'),260);
    if(!message)continue;
    const date = value(row.querySelector('.feed-item_date'),18);
    const time = value(row.querySelector('.feed-item_time'),12);
    rows.push([(date+' '+time).trim(),message]);
    if(rows.length>=40)break;
  }
  if(rows.length)return {state:'trace',bill:expected,rows};
  return {state:visible(document.querySelector('.feed-empty_text'))?'empty':'pending'};
})()
