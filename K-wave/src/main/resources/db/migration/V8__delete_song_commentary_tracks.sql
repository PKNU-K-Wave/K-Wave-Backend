-- K-Wave-Data 커밋 9233444 에서 k_music_final.csv 에서 빠진 낭송 트랙(아티스트 코멘터리) 95곡을 지운다.
-- 곡 적재는 이미 있는 곡을 건너뛰기만 하고 빠진 곡을 지우지 않아서, 기존 DB 에 남은 걸 여기서 정리한다.
-- 새로 만드는 DB 는 이 시점에 곡이 없으므로 아무것도 지워지지 않는다.
CREATE TEMPORARY TABLE `tmp_commentary_content` (
    `content_id` INT NOT NULL PRIMARY KEY
);

INSERT INTO `tmp_commentary_content` (`content_id`)
SELECT `content_id`
FROM `song`
WHERE `external_music_id` IN (
    'M02595', 'M02596', 'M02597', 'M02978', 'M02979', 'M02980', 'M02981', 'M02982',
    'M02983', 'M02984', 'M02985', 'M02986', 'M02987', 'M02988', 'M02989', 'M02990',
    'M02991', 'M02992', 'M02993', 'M05417', 'M05418', 'M05419', 'M05420', 'M05421',
    'M05422', 'M05423', 'M05595', 'M05596', 'M05597', 'M05598', 'M05599', 'M05600',
    'M05601', 'M05602', 'M05603', 'M05604', 'M05605', 'M05606', 'M05607', 'M05608',
    'M05609', 'M05610', 'M05611', 'M05612', 'M05613', 'M05614', 'M05615', 'M05691',
    'M05692', 'M05693', 'M05694', 'M05695', 'M05696', 'M05795', 'M05796', 'M05797',
    'M05798', 'M05799', 'M05800', 'M05801', 'M05802', 'M05803', 'M05884', 'M05885',
    'M05886', 'M05887', 'M05888', 'M05889', 'M05890', 'M05891', 'M05892', 'M05893',
    'M05894', 'M06518', 'M06519', 'M06520', 'M06521', 'M06522', 'M06523', 'M06524',
    'M06525', 'M06526', 'M06527', 'M06528', 'M06529', 'M06530', 'M06531', 'M06532',
    'M06533', 'M06534', 'M06535', 'M06536', 'M06537', 'M06538', 'M06539'
);

-- content 를 참조하는 쪽부터 지운다
DELETE FROM `favorite`
WHERE `content_id` IN (SELECT `content_id` FROM `tmp_commentary_content`);

-- MySQL 은 한 쿼리에서 임시 테이블을 두 번 참조하지 못해서 source/target 을 나눠 지운다
DELETE FROM `content_relations`
WHERE `source_content_id` IN (SELECT `content_id` FROM `tmp_commentary_content`);

DELETE FROM `content_relations`
WHERE `target_content_id` IN (SELECT `content_id` FROM `tmp_commentary_content`);

DELETE FROM `content_translation`
WHERE `content_id` IN (SELECT `content_id` FROM `tmp_commentary_content`);

DELETE FROM `song`
WHERE `content_id` IN (SELECT `content_id` FROM `tmp_commentary_content`);

DELETE FROM `content`
WHERE `content_id` IN (SELECT `content_id` FROM `tmp_commentary_content`);

DROP TEMPORARY TABLE `tmp_commentary_content`;
