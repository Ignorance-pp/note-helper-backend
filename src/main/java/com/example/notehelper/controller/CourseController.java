package com.example.notehelper.controller;

import com.example.notehelper.entity.Course;
import com.example.notehelper.mapper.CourseMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/course")
public class CourseController {

    @Autowired
    private CourseMapper courseMapper;

    @GetMapping("/list")
    public List<Course> list() {
        return courseMapper.selectList(null);
    }

    @PostMapping("/add")
    public String add(@RequestBody Course course) {
        courseMapper.insert(course);
        return "添加成功";
    }

    @DeleteMapping("/delete/{id}")
    public String delete(@PathVariable Long id) {
        courseMapper.deleteById(id);
        return "删除成功";
    }
}