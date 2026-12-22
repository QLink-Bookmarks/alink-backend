CREATE TABLE app_versions (
    id BIGSERIAL PRIMARY KEY,
    platform VARCHAR(10) NOT NULL UNIQUE,
    latest_version TEXT NOT NULL,
    minimum_version TEXT,
    store_url TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT now(),
    updated_at TIMESTAMP NOT NULL DEFAULT now(),
    CONSTRAINT app_versions_platform_check CHECK (platform IN ('IOS', 'ANDROID', 'EXTENSION'))
);

INSERT INTO app_versions (platform, latest_version, minimum_version, store_url)
VALUES
    ('IOS', '2.2.0', NULL, 'https://apps.apple.com/kr/app/arcalinki-%EC%95%84%EC%B9%B4%EB%A7%81%ED%82%A4-ai-%EB%B6%81%EB%A7%88%ED%81%AC-%EC%95%84%EC%B9%B4%EC%9D%B4%EB%B8%8C/id6788230955'),
    ('EXTENSION', '0.1.2', NULL, 'https://chromewebstore.google.com/detail/%EB%A7%81%ED%81%AC-%EB%A9%94%EC%9D%B4%ED%8A%B8-%E2%80%93-alink/nmicmlalhjbheafhedlocfdkebgemkjh');
