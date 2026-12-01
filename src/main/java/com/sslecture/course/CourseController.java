package com.sslecture.course;

import com.sslecture.common.api.ApiResponse;
import com.sslecture.common.api.BusinessException;
import com.sslecture.common.api.ErrorCode;
import com.sslecture.course.dto.CourseDetail;
import com.sslecture.course.dto.CourseList;
import com.sslecture.course.dto.CourseView;
import com.sslecture.lecturer.LecturerRepository;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 課程（backend_api_spec.md 第 3 節）：只供讀取，登入即可 */
@RestController
@RequestMapping("/courses")
class CourseController {

  private final CourseRepository courses;
  private final LecturerRepository lecturers;

  CourseController(CourseRepository courses, LecturerRepository lecturers) {
    this.courses = courses;
    this.lecturers = lecturers;
  }

  @GetMapping
  ApiResponse<CourseList> list(@RequestParam(required = false) String category) {
    List<CourseView> items =
        courses.findAllActive().stream()
            .filter(c -> category == null || category.isBlank() || c.getCategory().equals(category))
            .map(CourseView::of)
            .toList();
    return ApiResponse.ok(new CourseList(items, items.size()));
  }

  @GetMapping("/{courseId}")
  @Transactional(readOnly = true)
  ApiResponse<CourseDetail> detail(@PathVariable String courseId) {
    Course c =
        courses
            .findById(courseId)
            .filter(Course::isActive)
            .orElseThrow(() -> new BusinessException(ErrorCode.COURSE_NOT_FOUND));
    List<CourseDetail.Teacher> teachers =
        lecturers.findAllActive().stream()
            .filter(l -> l.getCourseIds().contains(courseId))
            .map(l -> new CourseDetail.Teacher(l.getId().toString(), l.getName(), l.getTitle()))
            .toList();
    return ApiResponse.ok(
        new CourseDetail(
            c.getId(),
            c.getTitle(),
            c.getCategory(),
            c.getDescription(),
            c.getCoverColor(),
            c.getDurationSeconds(),
            teachers));
  }
}
