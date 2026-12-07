create table analysis (
    id          bigint generated always as identity primary key,
    created_at  timestamptz not null default now(),
    top_n       int         not null,
    lines       bigint      not null,
    words       bigint      not null,
    characters  bigint      not null
);

create index analysis_created_at_idx on analysis (created_at desc, id desc);

create table analysis_word (
    analysis_id bigint not null references analysis (id) on delete cascade,
    rank        int    not null,
    word        text   not null,
    count       bigint not null,
    primary key (analysis_id, rank)
);
