import {readFileSync} from 'node:fs';
const source=name=>readFileSync(new URL(name,import.meta.url),'utf8');
const schema=source('schema.sql')
  .replaceAll('mimo_budget','pg_temp.test_budget')
  .replace('mimo_usage_opened','test_usage_opened')
  .replaceAll('mimo_usage','pg_temp.test_usage')
  .replace('create table if not exists pg_temp.test_usage','create temporary table test_usage')
  .replace('create or replace function','create function');
console.log('begin;\n'+schema+source('budget-test.sql')+'\nrollback;');
