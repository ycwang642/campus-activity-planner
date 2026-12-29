const SHANGHAI_TZ = 'Asia/Shanghai';

function getShanghaiParts(isoUtc) {
  if (!isoUtc) return null;
  const date = new Date(isoUtc);
  if (Number.isNaN(date.getTime())) return null;

  const formatter = new Intl.DateTimeFormat('en-CA', {
    timeZone: SHANGHAI_TZ,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hour12: false,
  });

  const parts = {};
  for (const part of formatter.formatToParts(date)) {
    if (part.type !== 'literal') {
      parts[part.type] = part.value;
    }
  }
  if (parts.hour === '24') {
    parts.hour = '00';
  }
  return parts;
}

export function formatShanghaiDateTime(isoUtc) {
  const p = getShanghaiParts(isoUtc);
  if (!p) return '—';
  return `${p.year}-${p.month}-${p.day} ${p.hour}:${p.minute}`;
}

export function formatShanghaiLocalDateTime(isoUtc) {
  const p = getShanghaiParts(isoUtc);
  if (!p) return '';
  return `${p.year}-${p.month}-${p.day} ${p.hour}:${p.minute}:${p.second}`;
}

export function formatShanghaiTime(isoUtc) {
  const p = getShanghaiParts(isoUtc);
  if (!p) return '—';
  return `${p.hour}:${p.minute}`;
}

export function getShanghaiDateKey(isoUtc) {
  const p = getShanghaiParts(isoUtc);
  if (!p) return '';
  return `${p.year}-${p.month}-${p.day}`;
}

export function formatShanghaiRange(startUtc, endUtc) {
  const start = getShanghaiParts(startUtc);
  const end = getShanghaiParts(endUtc);
  if (!start || !end) return '—';
  const startDate = `${start.year}-${start.month}-${start.day}`;
  const endDate = `${end.year}-${end.month}-${end.day}`;
  if (startDate === endDate) {
    return `${startDate} ${start.hour}:${start.minute} - ${end.hour}:${end.minute}`;
  }
  return `${startDate} ${start.hour}:${start.minute} ~ ${endDate} ${end.hour}:${end.minute}`;
}

/**
 * 将 Date 或 Asia/Shanghai 日期时间字符串转换为秒精度 UTC ISO 字符串。
 */
export function toUtcSecondsIso(value) {
  if (!value) return null;
  let date;
  if (value instanceof Date) {
    date = value;
  } else if (typeof value === 'string') {
    const local = value.length === 16 ? `${value}:00` : value;
    date = new Date(`${local.replace(' ', 'T')}+08:00`);
  } else {
    date = new Date(value);
  }
  if (Number.isNaN(date.getTime())) return null;
  return date.toISOString().replace(/\.\d{3}Z$/, 'Z');
}

/**
 * 返回指定年月（1-12）的左闭右开日期范围 { from, to }
 */
export function getMonthRange(year, month) {
  const pad = (n) => String(n).padStart(2, '0');
  const from = `${year}-${pad(month)}-01`;
  const nextYear = month === 12 ? year + 1 : year;
  const nextMonth = month === 12 ? 1 : month + 1;
  const to = `${nextYear}-${pad(nextMonth)}-01`;
  return { from, to };
}

export function getShanghaiTodayParts() {
  const parts = getShanghaiParts(new Date().toISOString());
  return {
    year: Number(parts.year),
    month: Number(parts.month),
    day: Number(parts.day),
    dateKey: `${parts.year}-${parts.month}-${parts.day}`,
  };
}
