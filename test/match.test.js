const assert = require('assert');
const names = require('../app/src/main/assets/names.js');
const { matchLines } = require('../app/src/main/assets/match.js');
const found = lines => matchLines(lines, names).found.map(f => [f.name, f.count, f.sure]);

assert.deepStrictEqual(found(['CITADEL', 'SHADE', 'NULN OIL', '18 ml']), [['Nuln Oil', 1, true]]);
assert.deepStrictEqual(found(['AGRAX', 'EARTHSHADE']), [['Agrax Earthshade', 1, true]]);
assert.deepStrictEqual(found(['BASE MACRAGE BLUE']), [['Macragge Blue', 1, false]]);
assert.deepStrictEqual(found(['Mephiston Red', 'Nuln 0il', 'Mephiston Red']), [['Mephiston Red', 2, true], ['Nuln Oil', 1, true]]);
assert.deepStrictEqual(found(['SPRAY', 'CHAOS BLACK']), [['Chaos Black spray', 1, false]]);
assert.deepStrictEqual(found(['Citadel', 'Layer', '12ml']), []);
assert.deepStrictEqual(matchLines(['Speedpaint', 'Hive Dweller'], names).other, ['Speedpaint', 'Hive Dweller']);
assert.strictEqual(new Set(names.map(n => n.toLowerCase())).size, names.length, 'duplicate names');
console.log('ok,', names.length, 'names');
