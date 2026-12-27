DO $$
declare
  device_a text := repeat('a',64);
  device_b text := repeat('b',64);
  id uuid := gen_random_uuid();
  r jsonb;
  token text;
begin
  assert pg_temp.test_budget(device_a,'status',null,null)->>'remaining'='20';
  assert (select count(*) from pg_temp.test_usage)=0;
  assert pg_temp.test_budget(device_a,'reserve',id,'image')->>'remaining'='10';
  assert pg_temp.test_budget(device_a,'reserve',gen_random_uuid(),'flash')->>'error'='busy';
  assert pg_temp.test_budget(device_b,'refund',id,'image')->>'sharedRemaining'='30';
  assert pg_temp.test_budget(device_a,'refund',id,'image')->>'remaining'='20';
  foreach token in array array[device_a,device_b] loop
    id:=gen_random_uuid();
    perform pg_temp.test_budget(token,'reserve',id,'image');
    perform pg_temp.test_budget(token,'finish',id,'image');
    assert pg_temp.test_budget(token,'reserve',gen_random_uuid(),'image')->>'error'='limit';
    for i in 1..5 loop
      id:=gen_random_uuid();
      perform pg_temp.test_budget(token,'reserve',id,'pro');
      perform pg_temp.test_budget(token,'finish',id,'pro');
    end loop;
    assert pg_temp.test_budget(token,'status',null,null)->>'remaining'='0';
    assert pg_temp.test_budget(token,'reserve',gen_random_uuid(),'flash')->>'error'='limit';
  end loop;
  assert pg_temp.test_budget(repeat('c',64),'reserve',gen_random_uuid(),'flash')->>'error'='shared_limit';
  update pg_temp.test_usage set opened=now()-interval '25 hours', expires=now()-interval '1 hour';
  r:=pg_temp.test_budget(device_a,'status',null,null);
  assert r->>'remaining'='20' and r->>'sharedRemaining'='40' and r->>'images'='1';
end $$;
