-- OUR DATE ♡ — Supabase setup
-- Run this once in Supabase Dashboard > SQL Editor > New query.
-- This starter schema is designed for one shared couple login used on both devices.
-- Do NOT put Supabase secret/service-role keys in the Android app or GitHub repository.

-- 1) User profile (one profile per Supabase Auth account)
create table if not exists public.profiles (
  user_id uuid primary key references auth.users(id) on delete cascade,
  username text,
  display_name text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

-- Create a basic profile automatically whenever an Auth user is created.
create or replace function public.handle_new_auth_user()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
  insert into public.profiles (user_id, username, display_name)
  values (
    new.id,
    nullif(lower(coalesce(new.raw_user_meta_data->>'username', split_part(coalesce(new.email, ''), '@', 1))), ''),
    nullif(coalesce(new.raw_user_meta_data->>'display_name', new.raw_user_meta_data->>'username'), '')
  )
  on conflict (user_id) do nothing;
  return new;
end;
$$;

drop trigger if exists on_auth_user_created_our_date on auth.users;
create trigger on_auth_user_created_our_date
after insert on auth.users
for each row execute procedure public.handle_new_auth_user();

-- 2) Events / date plans
create table if not exists public.events (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
  title text not null check (char_length(trim(title)) between 1 and 120),
  description text not null default '',
  location text not null default '',
  starts_at timestamptz not null,
  ends_at timestamptz,
  status text not null default 'planned' check (status in ('planned', 'confirmed', 'completed', 'postponed', 'cancelled')),
  is_main_event boolean not null default false,
  budget_amount numeric(12,2) not null default 0 check (budget_amount >= 0),
  reminder_day_before boolean not null default true,
  reminder_event_day boolean not null default true,
  reminder_hour_before boolean not null default true,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint events_valid_end check (ends_at is null or ends_at >= starts_at)
);
create index if not exists events_user_starts_idx on public.events (user_id, starts_at);

-- 3) Monthly budgets
create table if not exists public.budgets (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
  budget_year integer not null check (budget_year between 2000 and 2200),
  budget_month integer not null check (budget_month between 1 and 12),
  amount numeric(12,2) not null default 0 check (amount >= 0),
  currency text not null default 'PHP' check (char_length(currency) = 3),
  notes text not null default '',
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  unique (user_id, budget_year, budget_month)
);

-- 4) Expenses (can be linked to an event or recorded separately)
create table if not exists public.expenses (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
  event_id uuid references public.events(id) on delete set null,
  title text not null check (char_length(trim(title)) between 1 and 120),
  category text not null default 'Other',
  amount numeric(12,2) not null check (amount >= 0),
  paid_by text not null default 'Shared',
  spent_at timestamptz not null default now(),
  notes text not null default '',
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create index if not exists expenses_user_spent_idx on public.expenses (user_id, spent_at desc);
create index if not exists expenses_event_idx on public.expenses (event_id);

-- 5) Memories (photo files are stored in the private Storage bucket below)
create table if not exists public.memories (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
  event_id uuid references public.events(id) on delete set null,
  title text not null default '',
  note text not null default '',
  photo_path text,
  memory_date date not null default current_date,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create index if not exists memories_user_date_idx on public.memories (user_id, memory_date desc);

-- 6) Saved date ideas
create table if not exists public.date_ideas (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
  title text not null check (char_length(trim(title)) between 1 and 120),
  description text not null default '',
  estimated_budget numeric(12,2) not null default 0 check (estimated_budget >= 0),
  category text not null default 'Other',
  status text not null default 'saved' check (status in ('saved', 'planned', 'completed', 'archived')),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

-- 7) Per-device notification preferences
create table if not exists public.notification_settings (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
  day_before_enabled boolean not null default true,
  event_day_enabled boolean not null default true,
  hour_before_enabled boolean not null default true,
  partner_updates_enabled boolean not null default true,
  event_day_time time not null default '09:00',
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  unique (user_id)
);

-- 8) Device registrations for push notifications (FCM tokens are added by the app)
create table if not exists public.device_tokens (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
  device_label text not null default 'Android device',
  platform text not null default 'android' check (platform in ('android')),
  fcm_token text not null unique,
  last_seen_at timestamptz not null default now(),
  created_at timestamptz not null default now()
);
create index if not exists device_tokens_user_idx on public.device_tokens (user_id);

-- 9) updated_at helper and triggers
create or replace function public.set_updated_at()
returns trigger
language plpgsql
as $$
begin
  new.updated_at = now();
  return new;
end;
$$;

drop trigger if exists profiles_set_updated_at on public.profiles;
create trigger profiles_set_updated_at before update on public.profiles
for each row execute procedure public.set_updated_at();
drop trigger if exists events_set_updated_at on public.events;
create trigger events_set_updated_at before update on public.events
for each row execute procedure public.set_updated_at();
drop trigger if exists budgets_set_updated_at on public.budgets;
create trigger budgets_set_updated_at before update on public.budgets
for each row execute procedure public.set_updated_at();
drop trigger if exists expenses_set_updated_at on public.expenses;
create trigger expenses_set_updated_at before update on public.expenses
for each row execute procedure public.set_updated_at();
drop trigger if exists memories_set_updated_at on public.memories;
create trigger memories_set_updated_at before update on public.memories
for each row execute procedure public.set_updated_at();
drop trigger if exists date_ideas_set_updated_at on public.date_ideas;
create trigger date_ideas_set_updated_at before update on public.date_ideas
for each row execute procedure public.set_updated_at();
drop trigger if exists notification_settings_set_updated_at on public.notification_settings;
create trigger notification_settings_set_updated_at before update on public.notification_settings
for each row execute procedure public.set_updated_at();

-- 10) Enable Row Level Security on every app table
alter table public.profiles enable row level security;
alter table public.events enable row level security;
alter table public.budgets enable row level security;
alter table public.expenses enable row level security;
alter table public.memories enable row level security;
alter table public.date_ideas enable row level security;
alter table public.notification_settings enable row level security;
alter table public.device_tokens enable row level security;

-- Remove policies with these names first so this script can be safely re-run.
drop policy if exists "profiles_select_own" on public.profiles;
drop policy if exists "profiles_insert_own" on public.profiles;
drop policy if exists "profiles_update_own" on public.profiles;
create policy "profiles_select_own" on public.profiles for select to authenticated using (user_id = auth.uid());
create policy "profiles_insert_own" on public.profiles for insert to authenticated with check (user_id = auth.uid());
create policy "profiles_update_own" on public.profiles for update to authenticated using (user_id = auth.uid()) with check (user_id = auth.uid());

drop policy if exists "events_all_own" on public.events;
create policy "events_all_own" on public.events for all to authenticated using (user_id = auth.uid()) with check (user_id = auth.uid());
drop policy if exists "budgets_all_own" on public.budgets;
create policy "budgets_all_own" on public.budgets for all to authenticated using (user_id = auth.uid()) with check (user_id = auth.uid());
drop policy if exists "expenses_all_own" on public.expenses;
create policy "expenses_all_own" on public.expenses for all to authenticated using (user_id = auth.uid()) with check (user_id = auth.uid());
drop policy if exists "memories_all_own" on public.memories;
create policy "memories_all_own" on public.memories for all to authenticated using (user_id = auth.uid()) with check (user_id = auth.uid());
drop policy if exists "date_ideas_all_own" on public.date_ideas;
create policy "date_ideas_all_own" on public.date_ideas for all to authenticated using (user_id = auth.uid()) with check (user_id = auth.uid());
drop policy if exists "notification_settings_all_own" on public.notification_settings;
create policy "notification_settings_all_own" on public.notification_settings for all to authenticated using (user_id = auth.uid()) with check (user_id = auth.uid());
drop policy if exists "device_tokens_all_own" on public.device_tokens;
create policy "device_tokens_all_own" on public.device_tokens for all to authenticated using (user_id = auth.uid()) with check (user_id = auth.uid());

-- 11) Private storage bucket for couple memories.
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('memories', 'memories', false, 10485760, array['image/jpeg', 'image/png', 'image/webp', 'image/heic'])
on conflict (id) do update set
  public = false,
  file_size_limit = 10485760,
  allowed_mime_types = array['image/jpeg', 'image/png', 'image/webp', 'image/heic'];

drop policy if exists "memories_storage_read_own" on storage.objects;
drop policy if exists "memories_storage_insert_own" on storage.objects;
drop policy if exists "memories_storage_update_own" on storage.objects;
drop policy if exists "memories_storage_delete_own" on storage.objects;
create policy "memories_storage_read_own" on storage.objects
for select to authenticated using (bucket_id = 'memories' and (storage.foldername(name))[1] = auth.uid()::text);
create policy "memories_storage_insert_own" on storage.objects
for insert to authenticated with check (bucket_id = 'memories' and (storage.foldername(name))[1] = auth.uid()::text);
create policy "memories_storage_update_own" on storage.objects
for update to authenticated using (bucket_id = 'memories' and (storage.foldername(name))[1] = auth.uid()::text)
with check (bucket_id = 'memories' and (storage.foldername(name))[1] = auth.uid()::text);
create policy "memories_storage_delete_own" on storage.objects
for delete to authenticated using (bucket_id = 'memories' and (storage.foldername(name))[1] = auth.uid()::text);

-- 12) Allow authenticated app users to access their tables (RLS still restricts rows).
grant usage on schema public to authenticated;
grant select, insert, update, delete on public.profiles to authenticated;
grant select, insert, update, delete on public.events to authenticated;
grant select, insert, update, delete on public.budgets to authenticated;
grant select, insert, update, delete on public.expenses to authenticated;
grant select, insert, update, delete on public.memories to authenticated;
grant select, insert, update, delete on public.date_ideas to authenticated;
grant select, insert, update, delete on public.notification_settings to authenticated;
grant select, insert, update, delete on public.device_tokens to authenticated;

-- 13) Enable Supabase Realtime for shared app data (where publication is available).
do $$
declare
  table_name text;
begin
  if exists (select 1 from pg_publication where pubname = 'supabase_realtime') then
    foreach table_name in array array['events', 'budgets', 'expenses', 'memories', 'date_ideas', 'notification_settings'] loop
      if not exists (
        select 1 from pg_publication_tables
        where pubname = 'supabase_realtime'
          and schemaname = 'public'
          and tablename = table_name
      ) then
        execute format('alter publication supabase_realtime add table public.%I', table_name);
      end if;
    end loop;
  end if;
end;
$$;

-- IMPORTANT NOTES:
-- A) Both partners using the SAME Supabase Auth login see the same rows on all devices.
-- B) This schema intentionally scopes data to one auth user (one shared couple account).
-- C) Native scheduled reminders are implemented in the Android app; push notifications
--    for partner/device updates require Firebase Cloud Messaging + a secure server function.
-- D) Never put a Supabase service-role/secret key in the APK or this repository.
