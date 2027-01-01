// Turns the lines of text read from a photo into paint names.
const squash = s => s.toLowerCase().replace(/grey/g, 'gray').replace(/0/g, 'o').replace(/[1|!]/g, 'i').replace(/[^a-z0-9]/g, '');

function editDistance(a, b) {
  let prev = [...Array(b.length + 1).keys()];
  for (let i = 1; i <= a.length; i++) {
    const cur = [i];
    for (let j = 1; j <= b.length; j++) cur[j] = Math.min(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + (a[i - 1] === b[j - 1] ? 0 : 1));
    prev = cur;
  }
  return prev[b.length];
}

// Range and packaging words printed on pots. They are never a paint name by themselves.
const NOISE = /^(citadel|colour|color|base|layer|shade|contrast|dry|technical|air|spray|paint|games|workshop|gamesworkshop|\d+(ml|g)?|ml)$/;

// A name may run over up to three lines. Returns {found:[{name,count,sure}], other:[text]}.
function matchLines(lines, names) {
  const known = new Map();
  for (const n of names) {
    const k = squash(n.replace(/ spray$/i, ''));
    if (k && !known.has(k)) known.set(k, n.replace(/ spray$/i, ''));
  }
  const words = lines.map(l => String(l).split(/\s+/).filter(w => !NOISE.test(squash(w))).join(' '));
  const options = [];
  for (let start = 0; start < lines.length; start++) {
    for (let len = 1; len <= 3 && start + len <= lines.length; len++) {
      const used = words.slice(start, start + len);
      if (!used[0] || !used[len - 1]) continue;
      const text = squash(used.join(''));
      if (text.length < 4) continue;
      for (const [k, name] of known) {
        const allowed = k.length < 6 ? 0 : Math.floor(k.length / 6);
        if (Math.abs(k.length - text.length) > allowed) continue;
        const d = editDistance(text, k);
        if (d <= allowed) options.push({ start, len, name, d, size: k.length });
      }
    }
  }
  options.sort((a, b) => a.d / a.size - b.d / b.size || b.size - a.size || a.len - b.len);
  const taken = new Set(), found = new Map();
  for (const o of options) {
    const span = [...Array(o.len).keys()].map(i => o.start + i);
    if (span.some(i => taken.has(i))) continue;
    span.forEach(i => taken.add(i));
    const f = found.get(o.name) || { name: o.name, count: 0, sure: true, at: o.start };
    f.count++;
    f.sure = f.sure && o.d === 0;
    found.set(o.name, f);
  }
  const spray = lines.some(l => /\bspray\b/i.test(l));
  return {
    found: [...found.values()].sort((a, b) => a.at - b.at).map(f => ({ name: spray ? f.name + ' spray' : f.name, count: f.count, sure: f.sure && !spray })),
    other: [...new Set(words.filter((w, i) => !taken.has(i) && squash(w).length >= 4))]
  };
}
if (typeof module !== 'undefined') module.exports = { matchLines };
