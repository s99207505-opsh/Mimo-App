-- The API receives only the hash of a random installation token.
-- Viewing the balance never creates a row. An entry is added only on reservation.
create table if not exists mimo_usage (
  job uuid primary key,
  device text not null check (device ~ '^[a-f0-9]{64}$'),
  opened timestamptz not null,
  expires timestamptz not null,
  price smallint not null check (price in (1,2,3,10)),
  state text not null check (state in ('pending','finished','refunded'))
);
create index if not exists mimo_usage_opened on mimo_usage(opened);
revoke all on mimo_usage from public;

create or replace function mimo_budget(d text, op text, request_id uuid, kind text)
returns jsonb language plpgsql as $$
declare
  cost integer := case kind when 'flash' then 1 when 'pro' then 2 when 'thinking' then 3 when 'image' then 10 end;
  problem text;
  t timestamptz;
  until_at timestamptz;
  used integer;
  pics integer;
  total integer;
  total_pics integer;
  busy boolean;
begin
  if d is null or d !~ '^[a-f0-9]{64}$' then return '{"error":"auth"}'; end if;
  if op not in ('status','reserve','finish','refund') then raise exception 'invalid operation'; end if;
  -- All reservations share a small pool. Serialize updates across installations.
  if op <> 'status' then perform pg_advisory_xact_lock(731061,1); end if;
  t := clock_timestamp();
  if op in ('finish','refund') then
    update mimo_usage set state=case op when 'finish' then 'finished' else 'refunded' end
      where job=request_id and device=d and state='pending';
  end if;
  select coalesce(sum(price) filter(where device=d and expires>t),0),
         count(*) filter(where device=d and expires>t and price=10),
         max(expires) filter(where device=d and expires>t),
         coalesce(bool_or(device=d and state='pending' and opened>t-interval '3 minutes'),false),
         coalesce(sum(price),0),count(*) filter(where price=10)
    into used,pics,until_at,busy,total,total_pics
    from mimo_usage where opened>t-interval '24 hours' and state<>'refunded';
  if op='reserve' then
    if cost is null or request_id is null then raise exception 'invalid request';
    elsif busy then problem := 'busy';
    elsif used+cost>20 or (cost=10 and pics>=1) then problem := 'limit';
    elsif total+cost>40 or (cost=10 and total_pics>=2) then problem := 'shared_limit';
    else
      until_at := coalesce(until_at,t+interval '24 hours');
      insert into mimo_usage(job,device,opened,expires,price,state)
        values(request_id,d,t,until_at,cost,'pending');
      used := used+cost; total := total+cost;
      if cost=10 then pics := pics+1; total_pics := total_pics+1; end if;
    end if;
  end if;
  return jsonb_build_object('remaining',20-used,'images',1-pics,
    'sharedRemaining',40-total,'sharedImages',2-total_pics,
    'reset',coalesce((extract(epoch from until_at)*1000)::bigint,0),'error',problem);
end $$;
revoke all on function mimo_budget(text,text,uuid,text) from public;
