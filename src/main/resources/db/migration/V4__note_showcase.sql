-- 홈의 "직접 만든 것"에 보일 글. 그림은 본문의 첫 이미지를 쓰고, 본문에 이미지가 없을 때만 showcase_image를 쓴다.
alter table note add column showcase boolean not null default false;
alter table note add column showcase_image text;

-- 지금까지 제목으로 골라 보이던 두 글을 옮긴다
update note set showcase = true, showcase_image = '/img/showcase-roster.svg' where slug = '근무표-앱-프로젝트-사진-한-장으로-근무-일정-넣기';
update note set showcase = true, showcase_image = '/img/showcase-blog.svg' where slug = 'saip-블로그-프로젝트-진행하며-알게-된-것';
