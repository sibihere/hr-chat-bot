-- Sample Employees
INSERT INTO employees (employee_code, first_name, last_name, email, department, designation, date_of_joining)
VALUES
    ('EMP001', 'John', 'Doe', 'john.doe@company.com', 'Engineering', 'Senior Software Engineer', '2022-01-15'),
    ('EMP002', 'Jane', 'Smith', 'jane.smith@company.com', 'HR', 'HR Manager', '2021-03-20'),
    ('EMP003', 'Mike', 'Johnson', 'mike.johnson@company.com', 'Engineering', 'Team Lead', '2020-06-10'),
    ('EMP004', 'Sarah', 'Williams', 'sarah.williams@company.com', 'Finance', 'Financial Analyst', '2023-02-01')
ON CONFLICT (employee_code) DO NOTHING;

-- Sample Leave Balances (2026)
INSERT INTO leave_balances (employee_id, leave_type, total_allocated, used, balance, year)
VALUES
    (1, 'CASUAL', 12.0, 3.0, 9.0, 2026),
    (1, 'SICK', 7.0, 1.0, 6.0, 2026),
    (1, 'EARNED', 15.0, 5.0, 10.0, 2026),
    (1, 'PATERNITY', 5.0, 0.0, 5.0, 2026),
    (2, 'CASUAL', 12.0, 4.0, 8.0, 2026),
    (2, 'SICK', 7.0, 2.0, 5.0, 2026),
    (2, 'MATERNITY', 26.0, 0.0, 26.0, 2026),
    (3, 'CASUAL', 12.0, 6.0, 6.0, 2026),
    (3, 'PATERNITY', 5.0, 0.0, 5.0, 2026),
    (3, 'EARNED', 15.0, 8.0, 7.0, 2026)
ON CONFLICT (employee_id, leave_type, year) DO NOTHING;

-- Sample Salary Components
INSERT INTO salary_components (employee_id, component_type, amount, effective_from)
SELECT 1, 'BASIC', 80000.00, '2026-01-01'
WHERE NOT EXISTS (SELECT 1 FROM salary_components WHERE employee_id = 1 AND component_type = 'BASIC');

INSERT INTO salary_components (employee_id, component_type, amount, effective_from)
SELECT 1, 'HRA', 32000.00, '2026-01-01'
WHERE NOT EXISTS (SELECT 1 FROM salary_components WHERE employee_id = 1 AND component_type = 'HRA');

INSERT INTO salary_components (employee_id, component_type, amount, effective_from)
SELECT 1, 'DA', 8000.00, '2026-01-01'
WHERE NOT EXISTS (SELECT 1 FROM salary_components WHERE employee_id = 1 AND component_type = 'DA');

INSERT INTO salary_components (employee_id, component_type, amount, effective_from)
SELECT 1, 'TA', 1600.00, '2026-01-01'
WHERE NOT EXISTS (SELECT 1 FROM salary_components WHERE employee_id = 1 AND component_type = 'TA');

INSERT INTO salary_components (employee_id, component_type, amount, effective_from)
SELECT 2, 'BASIC', 75000.00, '2026-01-01'
WHERE NOT EXISTS (SELECT 1 FROM salary_components WHERE employee_id = 2 AND component_type = 'BASIC');

INSERT INTO salary_components (employee_id, component_type, amount, effective_from)
SELECT 2, 'HRA', 30000.00, '2026-01-01'
WHERE NOT EXISTS (SELECT 1 FROM salary_components WHERE employee_id = 2 AND component_type = 'HRA');

INSERT INTO salary_components (employee_id, component_type, amount, effective_from)
SELECT 2, 'DA', 7500.00, '2026-01-01'
WHERE NOT EXISTS (SELECT 1 FROM salary_components WHERE employee_id = 2 AND component_type = 'DA');

INSERT INTO salary_components (employee_id, component_type, amount, effective_from)
SELECT 3, 'BASIC', 95000.00, '2026-01-01'
WHERE NOT EXISTS (SELECT 1 FROM salary_components WHERE employee_id = 3 AND component_type = 'BASIC');

INSERT INTO salary_components (employee_id, component_type, amount, effective_from)
SELECT 3, 'HRA', 38000.00, '2026-01-01'
WHERE NOT EXISTS (SELECT 1 FROM salary_components WHERE employee_id = 3 AND component_type = 'HRA');

INSERT INTO salary_components (employee_id, component_type, amount, effective_from)
SELECT 3, 'DA', 9500.00, '2026-01-01'
WHERE NOT EXISTS (SELECT 1 FROM salary_components WHERE employee_id = 3 AND component_type = 'DA');
