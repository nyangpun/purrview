package com.backend.domain.post.controller;

import com.backend.domain.board.entity.Board;
import com.backend.domain.board.service.BoardService;
import com.backend.domain.member.entity.Member;
import com.backend.domain.member.service.MemberService;
import com.backend.domain.post.entity.Post;
import com.backend.domain.post.service.PostService;
import com.backend.global.security.dto.MemberContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PostControllerTests {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private MemberService memberService;

	@Autowired
	private BoardService boardService;

	@Autowired
	private PostService postService;

	private MemberContext writerContext;
	private MemberContext otherContext;
	private Board board;

	@BeforeEach
	void setUp() {
		Member writer = memberService.join("postwriter", "1234", "postwriter@example.com");
		writerContext = new MemberContext(writer, List.of(new SimpleGrantedAuthority("ROLE_USER")));

		Member other = memberService.join("postother", "1234", "postother@example.com");
		otherContext = new MemberContext(other, List.of(new SimpleGrantedAuthority("ROLE_USER")));

		board = boardService.create(990201L, "글 테스트 게시판");
	}

	private ResultActions postWrite(String title, String content) throws Exception {
		return mvc.perform(post("/board/" + board.getId() + "/post/write")
				.with(user(writerContext))
				.with(csrf())
				.param("title", title)
				.param("content", content));
	}

	private void expectWriteError(String title, String content) throws Exception {
		postWrite(title, content)
				.andExpect(status().is3xxRedirection())
				.andExpect(header().string("Location", startsWith("/board/" + board.getId() + "/post/write?errorMsg=")));

		assertThat(postService.findByBoardId(board.getId())).isEmpty();
	}

	private Post writePost() {
		postService.write("원래 제목", "원래 내용", board.getId(), writerContext.getId());
		return postService.findByBoardId(board.getId()).get(0);
	}

	private ResultActions postModify(MemberContext memberContext, Long boardId, Long postId, String title, String content) throws Exception {
		return mvc.perform(post("/board/" + boardId + "/post/" + postId + "/modify")
				.with(user(memberContext))
				.with(csrf())
				.param("title", title)
				.param("content", content));
	}

	private void expectModifyError(Post post, String title, String content) throws Exception {
		postModify(writerContext, board.getId(), post.getId(), title, content)
				.andExpect(status().is3xxRedirection())
				.andExpect(header().string("Location", startsWith("/board/" + board.getId() + "/post/" + post.getId() + "/modify?errorMsg=")));

		assertThat(postService.findById(post.getId()).getTitle()).isEqualTo("원래 제목");
		assertThat(postService.findById(post.getId()).getContent()).isEqualTo("원래 내용");
	}

	@Test
	void emptyTitle() throws Exception {
		expectWriteError("", "내용");
		expectWriteError("   ", "내용");
	}

	@Test
	void titleTooLong() throws Exception {
		expectWriteError("가".repeat(256), "내용");
	}

	@Test
	void emptyContent() throws Exception {
		expectWriteError("제목", "");
		expectWriteError("제목", "   ");
	}

	@Test
	void contentTooLong() throws Exception {
		expectWriteError("제목", "가".repeat(2001));
	}

	@Test
	void contentMaxLength() throws Exception {
		postWrite("가".repeat(255), "가".repeat(2000))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/board/" + board.getId()));

		List<Post> posts = postService.findByBoardId(board.getId());
		assertThat(posts).hasSize(1);
		assertThat(posts.get(0).getContent()).hasSize(2000);
	}

	@Test
	void crlfContentMaxLength() throws Exception {
		postWrite("제목", "가".repeat(999) + "\r\n" + "가".repeat(1000))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/board/" + board.getId()));

		List<Post> posts = postService.findByBoardId(board.getId());
		assertThat(posts).hasSize(1);
		assertThat(posts.get(0).getContent()).isEqualTo("가".repeat(999) + "\n" + "가".repeat(1000));
	}

	@Test
	void writeBoardNotFound() throws Exception {
		mvc.perform(post("/board/999999/post/write")
						.with(user(writerContext))
						.with(csrf())
						.param("title", "")
						.param("content", ""))
				.andExpect(status().isNotFound());
	}

	@Test
	void writeShowsError() throws Exception {
		mvc.perform(get("/board/" + board.getId() + "/post/write")
						.with(user(writerContext))
						.param("errorMsg", "내용을 입력해주세요."))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("내용을 입력해주세요.")))
				.andExpect(content().string(containsString("maxlength=\"2000\"")));
	}

	@Test
	void modifyErrors() throws Exception {
		Post post = writePost();

		expectModifyError(post, "", "새 내용");
		expectModifyError(post, "가".repeat(256), "새 내용");
		expectModifyError(post, "새 제목", "   ");
		expectModifyError(post, "새 제목", "가".repeat(2001));
	}

	@Test
	void modifyCrlfContent() throws Exception {
		Post post = writePost();

		postModify(writerContext, board.getId(), post.getId(), "새 제목", "가".repeat(999) + "\r\n" + "가".repeat(1000))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/board/" + board.getId() + "/post/" + post.getId()));

		assertThat(postService.findById(post.getId()).getTitle()).isEqualTo("새 제목");
		assertThat(postService.findById(post.getId()).getContent()).isEqualTo("가".repeat(999) + "\n" + "가".repeat(1000));
	}

	@Test
	void modifyOtherUserDenied() throws Exception {
		Post post = writePost();

		postModify(otherContext, board.getId(), post.getId(), "", "")
				.andExpect(status().isForbidden());

		assertThat(postService.findById(post.getId()).getTitle()).isEqualTo("원래 제목");
	}

	@Test
	void modifyNotFound() throws Exception {
		Post post = writePost();

		postModify(writerContext, board.getId(), 999999L, "", "")
				.andExpect(status().isNotFound());
		postModify(writerContext, 999999L, post.getId(), "", "")
				.andExpect(status().isNotFound());
	}

	@Test
	void modifyShowsError() throws Exception {
		Post post = writePost();

		mvc.perform(get("/board/" + board.getId() + "/post/" + post.getId() + "/modify")
						.with(user(writerContext))
						.param("errorMsg", "제목을 입력해주세요."))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("제목을 입력해주세요.")))
				.andExpect(content().string(containsString("maxlength=\"2000\"")));
	}
}
