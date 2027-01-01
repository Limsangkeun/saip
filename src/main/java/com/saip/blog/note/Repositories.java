package com.saip.blog.note;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface CategoryRepository extends JpaRepository<Category, Long> {

	Optional<Category> findBySlug(String slug);

	/** 사이드바가 모든 페이지에서 주제별 노트를 읽는다. 함께 가져오지 않으면 주제 수만큼 쿼리가 더 나간다(N+1). */
	@EntityGraph(attributePaths = "notes")
	List<Category> findAllByOrderByName();

}

interface NoteRepository extends JpaRepository<Note, Long> {

	Optional<Note> findBySlug(String slug);

	boolean existsBySlug(String slug);

	List<Note> findAllByOrderByCreatedAtDescIdDesc(Limit limit);

	List<Note> findByShowcaseTrueOrderByCreatedAtDescIdDesc();

	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("delete from Note n where n.slug = :slug")
	int deleteBySlug(String slug);

	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("update Note n set n.category = :to where n.category = :from")
	int moveAll(Category from, Category to);

	@Query("""
			select n from Note n
			where lower(n.title) like :pattern escape '\\' or lower(n.bodyMd) like :pattern escape '\\'
			order by n.updatedAt desc""")
	List<Note> search(String pattern);

}

interface NoteRevisionRepository extends JpaRepository<NoteRevision, Long> {

	List<NoteRevision> findByNoteOrderByIdDesc(Note note);

}
